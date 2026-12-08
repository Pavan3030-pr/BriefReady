package com.briefready.brief;

import java.time.Clock;

/** Instance-wide review budget. A reservation covers both inference passes. */
final class AiReviewBudget {
    private final int perMinute, perDay;
    private final Clock clock;
    private long minute=Long.MIN_VALUE,day=Long.MIN_VALUE;
    private int minuteCount,dayCount;

    AiReviewBudget(int perMinute,int perDay,Clock clock){
        this.perMinute=Math.max(0,perMinute);
        this.perDay=Math.max(0,perDay);
        this.clock=clock;
    }
    synchronized boolean reserve(){
        long now=clock.millis();
        long currentMinute=Math.floorDiv(now,60_000);
        long currentDay=Math.floorDiv(now,86_400_000);
        if(currentMinute>minute){minute=currentMinute;minuteCount=0;}
        if(currentDay>day){day=currentDay;dayCount=0;}
        if(minuteCount>=perMinute||dayCount>=perDay)return false;
        minuteCount++;dayCount++;
        return true;
    }
}
