package com.briefready.brief;

import java.time.Duration;
import java.util.function.LongSupplier;

/** Local, monotonic outage cooldown. Stores no request data or credentials.
 * A single probe is admitted after cooldown; healthy traffic remains bounded by
 * the existing independent provider semaphore and quota.
 */
final class ProviderCooldown {
    private final LongSupplier clock;
    private final long duration;
    private boolean open,probing;
    private long openedAt;
    ProviderCooldown(Duration duration){this(duration,System::nanoTime);}
    ProviderCooldown(Duration duration,LongSupplier clock){this.duration=duration.toNanos();this.clock=clock;}
    synchronized boolean admit(){
        if(!open)return true;
        if(probing||clock.getAsLong()-openedAt<duration)return false;
        probing=true;
        return true;
    }
    synchronized void failed(){open=true;probing=false;openedAt=clock.getAsLong();}
    synchronized void succeeded(){open=false;probing=false;}
    synchronized void abandoned(){if(probing)probing=false;}
}
