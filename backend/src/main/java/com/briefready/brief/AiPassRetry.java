package com.briefready.brief;

import com.fasterxml.jackson.core.JsonProcessingException;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeoutException;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** At most one additional provider call across both passes, within a shared deadline. */
final class AiPassRetry {
    private static final Logger LOG=LoggerFactory.getLogger(AiPassRetry.class);
    private final LongSupplier nanoTime;
    private final long started, totalNanos;
    private final BooleanSupplier reserveRetry;
    private boolean retryUsed;
    AiPassRetry(Duration total,BooleanSupplier reserveRetry){
        this(total,reserveRetry,System::nanoTime);
    }
    AiPassRetry(Duration total,BooleanSupplier reserveRetry,LongSupplier nanoTime){
        this.nanoTime=nanoTime;
        this.started=nanoTime.getAsLong();
        this.totalNanos=total.toNanos();
        this.reserveRetry=reserveRetry;
    }
    @FunctionalInterface interface Attempt<T>{
        Optional<T> run(Duration deadline) throws Exception;
    }
    static final class RetryableResponse extends Exception {
        RetryableResponse(){super("Provider returned an unusable or transient response");}
    }
    <T> Optional<T> run(String pass,Duration limit,Attempt<T> attempt) throws Exception {
        while(true){
            long remaining=totalNanos-(nanoTime.getAsLong()-started);
            if(remaining<=0)return Optional.empty();
            try {
                return attempt.run(Duration.ofNanos(Math.min(remaining,limit.toNanos())));
            }catch(RetryableResponse|JsonProcessingException|IllegalArgumentException|ExecutionException|TimeoutException ex){
                LOG.info("AI pass {} rejected: {}",pass,ex.getClass().getSimpleName());
                if(retryUsed||totalNanos-(nanoTime.getAsLong()-started)<Duration.ofSeconds(2).toNanos()||!reserveRetry.getAsBoolean())return Optional.empty();
                retryUsed=true;
                LOG.info("AI pass {}: one bounded retry reserved",pass);
            }
        }
    }
}
