package com.briefready.brief;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.*;
import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.Flow;
import static org.junit.jupiter.api.Assertions.*;

class BoundedHttpResponseTest {
    static final class Subscription implements Flow.Subscription {
        boolean cancelled;
        @Override public void request(long n){}
        @Override public void cancel(){cancelled=true;}
    }
    @Test void exactLimitAccepted() throws Exception {
        var s=new BoundedHttpResponse.Subscriber(4);
        s.onSubscribe(new Subscription());
        s.onNext(List.of(ByteBuffer.wrap(new byte[]{1,2}),ByteBuffer.wrap(new byte[]{3,4})));
        s.onComplete();
        assertArrayEquals(new byte[]{1,2,3,4},s.getBody().toCompletableFuture().get());
    }
    @Test void oversizedResponseCancelled(){
        var s=new BoundedHttpResponse.Subscriber(4);var sub=new Subscription();
        s.onSubscribe(sub);
        s.onNext(List.of(ByteBuffer.wrap(new byte[3])));
        s.onNext(List.of(ByteBuffer.wrap(new byte[2])));
        assertTrue(sub.cancelled);
        assertThrows(ExecutionException.class,()->s.getBody().toCompletableFuture().get());
    }
    @Test void deadlineIncludesStalledBody() throws Exception {
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        var headers=new CountDownLatch(1);var release=new CountDownLatch(1);
        server.createContext("/",exchange->{
            try(exchange){
                exchange.sendResponseHeaders(200,0);
                exchange.getResponseBody().write(1);
                exchange.getResponseBody().flush();
                headers.countDown();
                try{release.await(10,TimeUnit.SECONDS);}catch(InterruptedException ex){Thread.currentThread().interrupt();}
            }
        });
        server.start();
        try(var client=HttpClient.newHttpClient()){
            var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+server.getAddress().getPort()+"/")).build();
            try{
                assertThrows(TimeoutException.class,()->BoundedHttpResponse.send(client,request,1024,Duration.ofSeconds(2)));
                assertEquals(0,headers.getCount(),"Response headers must have arrived before the body timeout");
            }finally{release.countDown();}
        }finally{release.countDown();server.stop(0);}
    }
}
