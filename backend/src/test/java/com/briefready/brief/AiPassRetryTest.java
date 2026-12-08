package com.briefready.brief;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AiPassRetryTest {
    @Test void recoversMalformedPassOnce() throws Exception{
        var attempts=new AtomicInteger();var reservations=new AtomicInteger();
        var retry=new AiPassRetry(Duration.ofSeconds(22),()->{reservations.incrementAndGet();return true;});
        assertEquals(Optional.of("validated"),retry.run("extract",Duration.ofSeconds(9),d->{
            if(attempts.incrementAndGet()==1)throw new IllegalArgumentException("invalid schema");
            return Optional.of("validated");
        }));
        assertEquals(2,attempts.get());assertEquals(1,reservations.get());
        assertTrue(retry.run("verify",Duration.ofSeconds(9),d->{throw new AiPassRetry.RetryableResponse();}).isEmpty());
        assertEquals(1,reservations.get());
    }
    @Test void permanentEmptyResponseIsNotRetried() throws Exception{
        var attempts=new AtomicInteger();
        var retry=new AiPassRetry(Duration.ofSeconds(22),()->fail("must not retry a permanent failure"));
        assertTrue(retry.run("extract",Duration.ofSeconds(9),d->{attempts.incrementAndGet();return Optional.empty();}).isEmpty());
        assertEquals(1,attempts.get());
    }
    @Test void exhaustedQuotaPreventsRetry() throws Exception{
        var attempts=new AtomicInteger();
        var retry=new AiPassRetry(Duration.ofSeconds(22),()->false);
        assertTrue(retry.run("extract",Duration.ofSeconds(9),d->{attempts.incrementAndGet();throw new AiPassRetry.RetryableResponse();}).isEmpty());
        assertEquals(1,attempts.get());
    }
    @Test void totalDeadlineLimitsSecondPass() throws Exception{
        var clock=new AtomicLong();
        var retry=new AiPassRetry(Duration.ofSeconds(22),()->true,clock::get);
        assertEquals(Optional.of("first"),retry.run("extract",Duration.ofSeconds(9),d->{assertEquals(Duration.ofSeconds(9),d);clock.set(Duration.ofSeconds(19).toNanos());return Optional.of("first");}));
        assertEquals(Optional.of("second"),retry.run("verify",Duration.ofSeconds(9),d->{assertEquals(Duration.ofSeconds(3),d);clock.set(Duration.ofSeconds(22).toNanos());return Optional.of("second");}));
        assertTrue(retry.run("verify",Duration.ofSeconds(9),d->fail("deadline expired")).isEmpty());
    }
}
