package com.briefready.brief;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ProviderCooldownTest {
    @Test void healthyStateAdmitsNormalConcurrentTraffic(){
        var gate=new ProviderCooldown(Duration.ofSeconds(30),()->0L);
        assertTrue(gate.admit());assertTrue(gate.admit());
    }
    @Test void outageSuppressesNewCallsAndAdmitsOneRecoveryProbe(){
        var clock=new AtomicLong();
        var gate=new ProviderCooldown(Duration.ofSeconds(30),clock::get);
        assertTrue(gate.admit());gate.failed();
        assertFalse(gate.admit());
        clock.set(Duration.ofSeconds(29).toNanos());assertFalse(gate.admit());
        clock.set(Duration.ofSeconds(30).toNanos());assertTrue(gate.admit());assertFalse(gate.admit());
        gate.succeeded();assertTrue(gate.admit());assertTrue(gate.admit());
    }
    @Test void failedProbeStartsFreshCooldown(){
        var clock=new AtomicLong();
        var gate=new ProviderCooldown(Duration.ofSeconds(30),clock::get);
        gate.failed();clock.set(Duration.ofSeconds(30).toNanos());assertTrue(gate.admit());
        gate.failed();clock.set(Duration.ofSeconds(59).toNanos());assertFalse(gate.admit());
        clock.set(Duration.ofSeconds(60).toNanos());assertTrue(gate.admit());
    }
    @Test void quotaExhaustionDoesNotTrapRecoveryProbe(){
        var clock=new AtomicLong();
        var gate=new ProviderCooldown(Duration.ofSeconds(30),clock::get);
        gate.failed();clock.set(Duration.ofSeconds(30).toNanos());assertTrue(gate.admit());
        gate.abandoned();assertTrue(gate.admit());
    }
}
