package com.briefready.brief;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.Flow;

/** Bounds both streamed response size and time to completion, not just headers. */
final class BoundedHttpResponse {
    private BoundedHttpResponse() {}

    static HttpResponse<byte[]> send(HttpClient client, HttpRequest request, int maxBytes, Duration timeout)
            throws InterruptedException, ExecutionException, TimeoutException {
        var future=client.sendAsync(request, info->new Subscriber(maxBytes));
        try {
            return future.get(timeout.toMillis(),TimeUnit.MILLISECONDS);
        } finally {
            if(!future.isDone())future.cancel(true);
        }
    }

    static final class Subscriber implements HttpResponse.BodySubscriber<byte[]> {
        private final int limit;
        private final ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        private final CompletableFuture<byte[]> result=new CompletableFuture<>();
        private Flow.Subscription subscription;
        Subscriber(int limit){if(limit<1)throw new IllegalArgumentException("Positive limit required");this.limit=limit;}
        @Override public CompletionStage<byte[]> getBody(){return result;}
        @Override public void onSubscribe(Flow.Subscription next){
            if(subscription!=null){next.cancel();return;}
            subscription=next;next.request(1);
        }
        @Override public void onNext(List<ByteBuffer> buffers){
            if(result.isDone())return;
            for(var buffer:buffers){
                int length=buffer.remaining();
                if(length>limit-bytes.size()){
                    subscription.cancel();
                    result.completeExceptionally(new IOException("Provider response exceeded byte limit"));
                    return;
                }
                byte[] chunk=new byte[length];buffer.get(chunk);bytes.writeBytes(chunk);
            }
            subscription.request(1);
        }
        @Override public void onError(Throwable error){result.completeExceptionally(error);}
        @Override public void onComplete(){result.complete(bytes.toByteArray());}
    }
}
