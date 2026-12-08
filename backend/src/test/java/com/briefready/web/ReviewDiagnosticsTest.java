package com.briefready.web;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import static org.junit.jupiter.api.Assertions.*;

class ReviewDiagnosticsTest {
    @Test void countsModesAndDisjointLatencyBuckets(){
        var clock=new AtomicLong();var metrics=new ReviewDiagnostics(clock::get);
        long first=metrics.begin();clock.addAndGet(Duration.ofMillis(100).toNanos());metrics.finish(first,200,ReviewDiagnostics.Mode.LOCAL);
        long second=metrics.begin();clock.addAndGet(Duration.ofMillis(101).toNanos());metrics.finish(second,200,ReviewDiagnostics.Mode.AI);
        long third=metrics.begin();clock.addAndGet(Duration.ofSeconds(2).toNanos());metrics.finish(third,200,ReviewDiagnostics.Mode.FALLBACK);
        long fourth=metrics.begin();clock.addAndGet(Duration.ofSeconds(6).toNanos());metrics.finish(fourth,200,null);
        var s=metrics.snapshot();
        assertEquals(4,s.completed());assertEquals(4,s.success());assertEquals(1,s.local());assertEquals(1,s.ai());assertEquals(1,s.fallback());assertEquals(1,s.unclassified());
        assertEquals(1,s.fast());assertEquals(1,s.medium());assertEquals(1,s.slow());assertEquals(1,s.verySlow());assertEquals(0,s.active());
    }
    @Test void failedRequestsNeverCountAsSuccessfulModes(){
        var metrics=new ReviewDiagnostics(()->0L);
        for(int status:new int[]{400,403,429,503,500,302})metrics.finish(metrics.begin(),status,ReviewDiagnostics.Mode.AI);
        var s=metrics.snapshot();assertEquals(6,s.completed());assertEquals(2,s.invalid());assertEquals(1,s.throttled());assertEquals(1,s.busy());assertEquals(1,s.serverError());assertEquals(1,s.other());assertEquals(0,s.ai());
    }
    @Test void tracksOverlappingRequestsAndPeak(){
        var metrics=new ReviewDiagnostics(()->0L);long a=metrics.begin(),b=metrics.begin();
        assertEquals(2,metrics.snapshot().active());metrics.finish(a,200,ReviewDiagnostics.Mode.LOCAL);
        assertEquals(1,metrics.snapshot().active());metrics.finish(b,200,ReviewDiagnostics.Mode.LOCAL);
        assertEquals(0,metrics.snapshot().active());assertEquals(2,metrics.snapshot().peak());
    }
    private MockHttpServletRequest review(){
        var req=new MockHttpServletRequest("POST","/api/v1/briefs");req.setContentType("application/json");req.setContent(new byte[]{123,125});return req;
    }
    @Test void filterCapturesRejectedAndSuccessfulRequestsWithoutExposingMetrics()throws Exception{
        var metrics=new ReviewDiagnostics(()->0L);var filter=new PublicReviewFilter(60,false,240,16,metrics);
        var rejected=review();rejected.addHeader("Sec-Fetch-Site","cross-site");var res=new MockHttpServletResponse();
        filter.doFilter(rejected,res,(a,b)->fail("cross-site blocked"));assertEquals(403,res.getStatus());
        var accepted=new MockHttpServletResponse();
        filter.doFilter(review(),accepted,(a,b)->a.setAttribute(ReviewDiagnostics.OUTCOME_ATTRIBUTE,ReviewDiagnostics.Mode.FALLBACK));
        assertEquals(1,metrics.snapshot().invalid());assertEquals(1,metrics.snapshot().fallback());
        assertFalse(accepted.getContentAsString().contains("review_metrics"));
        filter.doFilter(new MockHttpServletRequest("GET","/api/v1/health"),new MockHttpServletResponse(),(a,b)->{});
        assertEquals(2,metrics.snapshot().completed());
    }
    @Test void thrownErrorIsCountedAndActiveGaugeReleased(){
        var metrics=new ReviewDiagnostics(()->0L);var filter=new PublicReviewFilter(60,false,240,16,metrics);
        assertThrows(jakarta.servlet.ServletException.class,()->filter.doFilter(review(),new MockHttpServletResponse(),(a,b)->{throw new jakarta.servlet.ServletException("synthetic");}));
        assertEquals(1,metrics.snapshot().serverError());assertEquals(0,metrics.snapshot().active());
    }
}
