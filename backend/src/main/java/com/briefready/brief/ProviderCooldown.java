package com.briefready.brief;

import java.time.Duration;
import java.util.Optional;
import java.util.function.LongSupplier;

/** Instance-local monotonic circuit gate. Admissions belong to a specific
 * generation. Late or duplicate completions cannot mutate a newer outage or
 * release another request's recovery probe. No request data is retained. */
final class ProviderCooldown {
    static final class Admission {
        private final ProviderCooldown owner;
        private final long generation;
        private final boolean probe;
        private boolean completed;
        private Admission(ProviderCooldown owner,long generation,boolean probe){
            this.owner=owner;this.generation=generation;this.probe=probe;
        }
    }
    private final LongSupplier clock;
    private final long duration;
    private boolean open,probing;
    private long openedAt,generation;
    ProviderCooldown(Duration duration){this(duration,System::nanoTime);}
    ProviderCooldown(Duration duration,LongSupplier clock){this.duration=duration.toNanos();this.clock=clock;}
    synchronized Optional<Admission> admit(){
        if(!open)return Optional.of(new Admission(this,generation,false));
        if(probing||clock.getAsLong()-openedAt<duration)return Optional.empty();
        probing=true;
        return Optional.of(new Admission(this,generation,true));
    }
    private boolean complete(Admission admission){
        if(admission==null||admission.owner!=this||admission.completed)return false;
        admission.completed=true;
        return admission.generation==generation;
    }
    synchronized void failed(Admission admission){
        if(!complete(admission))return;
        open=true;probing=false;openedAt=clock.getAsLong();generation++;
    }
    synchronized void succeeded(Admission admission){
        if(!complete(admission))return;
        if(admission.probe){open=false;probing=false;generation++;}
    }
    synchronized void abandoned(Admission admission){
        if(!complete(admission))return;
        if(admission.probe)probing=false;
    }
}
