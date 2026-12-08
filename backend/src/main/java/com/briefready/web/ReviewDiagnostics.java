package com.briefready.web;

import java.time.Duration;
import java.util.function.LongSupplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Fixed-cardinality operational counters. No client text, addresses, IDs or secrets.
 * Emits a cumulative summary at most once per minute when review traffic completes.
 * State is instance-local and resets on restart. Not a public metrics endpoint. */
@Component
public final class ReviewDiagnostics {
    public static final String OUTCOME_ATTRIBUTE=ReviewDiagnostics.class.getName()+".outcome";
    public enum Mode { LOCAL, AI, FALLBACK }
    private static final Logger LOG=LoggerFactory.getLogger(ReviewDiagnostics.class);
    private static final long INTERVAL=Duration.ofMinutes(1).toNanos();
    private final LongSupplier clock;
    private long lastReport,completed,success,invalid,throttled,busy,serverError,other;
    private long local,ai,fallback,unclassified,fast,medium,slow,verySlow;
    private int active,peak;
    public ReviewDiagnostics(){this(System::nanoTime);}
    ReviewDiagnostics(LongSupplier clock){this.clock=clock;this.lastReport=clock.getAsLong();}
    synchronized long begin(){active++;peak=Math.max(peak,active);return clock.getAsLong();}
    synchronized void finish(long started,int status,Mode mode){
        long now=clock.getAsLong(),elapsed=Math.max(0,now-started);
        active--;completed++;
        if(status>=200&&status<300){
            success++;
            if(mode==Mode.LOCAL)local++;else if(mode==Mode.AI)ai++;else if(mode==Mode.FALLBACK)fallback++;else unclassified++;
            if(elapsed<=Duration.ofMillis(100).toNanos())fast++;
            else if(elapsed<=Duration.ofSeconds(1).toNanos())medium++;
            else if(elapsed<=Duration.ofSeconds(5).toNanos())slow++;
            else verySlow++;
        }else if(status==429)throttled++;
        else if(status==503)busy++;
        else if(status>=400&&status<500)invalid++;
        else if(status>=500)serverError++;
        else other++;
        if(now-lastReport>=INTERVAL){
            lastReport=now;
            LOG.info("review_metrics completed={} success={} invalid={} throttled={} busy={} serverError={} other={} local={} ai={} fallback={} unclassified={} active={} peak={} successLatencyLe100ms={} successLatency100msTo1s={} successLatency1sTo5s={} successLatencyGt5s={}",
                completed,success,invalid,throttled,busy,serverError,other,local,ai,fallback,unclassified,active,peak,fast,medium,slow,verySlow);
        }
    }
    record Snapshot(long completed,long success,long invalid,long throttled,long busy,long serverError,long other,long local,long ai,long fallback,long unclassified,int active,int peak,long fast,long medium,long slow,long verySlow){}
    synchronized Snapshot snapshot(){return new Snapshot(completed,success,invalid,throttled,busy,serverError,other,local,ai,fallback,unclassified,active,peak,fast,medium,slow,verySlow);}
}
