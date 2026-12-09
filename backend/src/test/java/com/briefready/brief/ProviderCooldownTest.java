package com.briefready.brief;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ProviderCooldownTest {
    @Test void healthyStateAdmitsNormalConcurrentTraffic(){
        var gate=new ProviderCooldown(Duration.ofSeconds(30),()->0L);
        assertTrue(gate.admit().isPresent());assertTrue(gate.admit().isPresent());
    }
    @Test void outageSuppressesNewCallsAndAdmitsOneRecoveryProbe(){
        var clock=new AtomicLong();
        var gate=new ProviderCooldown(Duration.ofSeconds(30),clock::get);
        gate.failed(gate.admit().orElseThrow());
        assertTrue(gate.admit().isEmpty());
        clock.set(Duration.ofSeconds(29).toNanos());assertTrue(gate.admit().isEmpty());
        clock.set(Duration.ofSeconds(30).toNanos());var probe=gate.admit().orElseThrow();assertTrue(gate.admit().isEmpty());
        gate.succeeded(probe);assertTrue(gate.admit().isPresent());assertTrue(gate.admit().isPresent());
    }
    @Test void failedProbeStartsFreshCooldown(){
        var clock=new AtomicLong();
        var gate=new ProviderCooldown(Duration.ofSeconds(30),clock::get);
        gate.failed(gate.admit().orElseThrow());clock.set(Duration.ofSeconds(30).toNanos());
        gate.failed(gate.admit().orElseThrow());
        clock.set(Duration.ofSeconds(59).toNanos());assertTrue(gate.admit().isEmpty());
        clock.set(Duration.ofSeconds(60).toNanos());assertTrue(gate.admit().isPresent());
    }
    @Test void quotaExhaustionDoesNotTrapRecoveryProbe(){
        var clock=new AtomicLong();
        var gate=new ProviderCooldown(Duration.ofSeconds(30),clock::get);
        gate.failed(gate.admit().orElseThrow());clock.set(Duration.ofSeconds(30).toNanos());
        gate.abandoned(gate.admit().orElseThrow());assertTrue(gate.admit().isPresent());
    }
    @Test void lateHealthySuccessCannotCloseNewOutage(){
        var clock=new AtomicLong();var gate=new ProviderCooldown(Duration.ofSeconds(30),clock::get);
        var first=gate.admit().orElseThrow();var second=gate.admit().orElseThrow();
        gate.failed(first);gate.succeeded(second);assertTrue(gate.admit().isEmpty());
    }
    @Test void lateFailureCannotInvalidateNewRecoveryProbe(){
        var clock=new AtomicLong();var gate=new ProviderCooldown(Duration.ofSeconds(30),clock::get);
        var first=gate.admit().orElseThrow();var second=gate.admit().orElseThrow();
        gate.failed(first);clock.set(Duration.ofSeconds(30).toNanos());var probe=gate.admit().orElseThrow();
        gate.failed(second);assertTrue(gate.admit().isEmpty());
        gate.succeeded(probe);assertTrue(gate.admit().isPresent());
    }
    @Test void oldFailureCannotReopenRecoveredGate(){
        var clock=new AtomicLong();var gate=new ProviderCooldown(Duration.ofSeconds(30),clock::get);
        var first=gate.admit().orElseThrow();var second=gate.admit().orElseThrow();
        gate.failed(first);clock.set(Duration.ofSeconds(30).toNanos());gate.succeeded(gate.admit().orElseThrow());
        gate.failed(second);assertTrue(gate.admit().isPresent());
    }
    @Test void duplicateAbandonmentCannotReleaseReplacementProbe(){
        var clock=new AtomicLong();var gate=new ProviderCooldown(Duration.ofSeconds(30),clock::get);
        gate.failed(gate.admit().orElseThrow());clock.set(Duration.ofSeconds(30).toNanos());
        var old=gate.admit().orElseThrow();gate.abandoned(old);var current=gate.admit().orElseThrow();
        gate.abandoned(old);gate.succeeded(old);assertTrue(gate.admit().isEmpty());
        gate.succeeded(current);assertTrue(gate.admit().isPresent());
    }
    @Test void repeatedOutagesRecoverWithoutRetainingOldAdmissions(){
        var clock=new AtomicLong();
        var gate=new ProviderCooldown(Duration.ofSeconds(30),clock::get);
        for(int i=0;i<5;i++){
            var old=gate.admit().orElseThrow();
            gate.failed(old);
            assertTrue(gate.admit().isEmpty());
            clock.addAndGet(Duration.ofSeconds(30).toNanos());
            var probe=gate.admit().orElseThrow();
            assertTrue(gate.admit().isEmpty());
            gate.succeeded(probe);
            gate.failed(old);
            assertTrue(gate.admit().isPresent());
        }
    }
    @Test void foreignAdmissionCannotAffectGate(){
        var gate=new ProviderCooldown(Duration.ofSeconds(30),()->0L);
        var other=new ProviderCooldown(Duration.ofSeconds(30),()->0L);
        var admission=other.admit().orElseThrow();gate.failed(admission);assertTrue(gate.admit().isPresent());
        other.failed(admission);assertTrue(other.admit().isEmpty());
    }
}
