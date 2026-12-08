package com.briefready.brief;
import java.time.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AiReviewBudgetTest {
    static final class MutableClock extends Clock {
        private Instant now=Instant.EPOCH;
        @Override public ZoneId getZone(){return ZoneOffset.UTC;}
        @Override public Clock withZone(ZoneId zone){return this;}
        @Override public Instant instant(){return now;}
        void advance(long seconds){now=now.plusSeconds(seconds);}
    }
    @Test void minuteAndDayCapsResetIndependently(){
        var clock=new MutableClock();var budget=new AiReviewBudget(2,3,clock);
        assertTrue(budget.reserve());assertTrue(budget.reserve());assertFalse(budget.reserve());
        clock.advance(60);assertTrue(budget.reserve());assertFalse(budget.reserve());
        clock.advance(60);assertFalse(budget.reserve());
        clock.advance(86400);assertTrue(budget.reserve());
    }
    @Test void zeroDisablesExternalReviews(){
        assertFalse(new AiReviewBudget(0,120,Clock.systemUTC()).reserve());
        assertFalse(new AiReviewBudget(6,0,Clock.systemUTC()).reserve());
    }
    @Test void concurrentReservationsCannotOverspend() throws Exception{
        var budget=new AiReviewBudget(6,120,Clock.fixed(Instant.EPOCH,ZoneOffset.UTC));
        try(var executor=Executors.newFixedThreadPool(12)){
            var results=new java.util.ArrayList<Future<Boolean>>();
            for(int i=0;i<30;i++)results.add(executor.submit(budget::reserve));
            int accepted=0;
            for(var result:results)if(result.get())accepted++;
            assertEquals(6,accepted);
        }
    }
    @Test void backwardClockDoesNotRefillBudget(){
        var clock=new MutableClock();var budget=new AiReviewBudget(1,1,clock);
        assertTrue(budget.reserve());clock.advance(-60);assertFalse(budget.reserve());
    }
}
