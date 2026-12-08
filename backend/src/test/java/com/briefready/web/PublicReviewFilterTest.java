package com.briefready.web;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.*;
import java.time.*;
import java.nio.charset.StandardCharsets;
import static org.junit.jupiter.api.Assertions.*;
class PublicReviewFilterTest {
    private MockHttpServletRequest request(String body){
        var req=new MockHttpServletRequest("POST","/api/v1/briefs");
        req.setContentType("application/json");req.setContent(body.getBytes(StandardCharsets.UTF_8));return req;
    }
    @Test void securityHeadersAndBodyPreserved() throws Exception{
        var filter=new PublicReviewFilter(60,false);
        var req=request("{\"request\":\"hello\"}");var res=new MockHttpServletResponse();
        filter.doFilter(req,res,(a,b)->assertEquals("{\"request\":\"hello\"}",new String(a.getInputStream().readAllBytes(),StandardCharsets.UTF_8)));
        assertEquals("DENY",res.getHeader("X-Frame-Options"));
        assertEquals("nosniff",res.getHeader("X-Content-Type-Options"));
        assertEquals("no-store",res.getHeader("Cache-Control"));
        assertTrue(res.getHeader("Content-Security-Policy").contains("frame-ancestors 'none'"));
    }
    @Test void oversizedBodyRejected() throws Exception{
        var res=new MockHttpServletResponse();
        new PublicReviewFilter(60,false).doFilter(request("x".repeat(131073)),res,(a,b)->fail("must not reach controller"));
        assertEquals(413,res.getStatus());
    }
    @Test void crossSiteRejected() throws Exception{
        var req=request("{}");req.addHeader("Sec-Fetch-Site","cross-site");
        var res=new MockHttpServletResponse();
        new PublicReviewFilter(60,false).doFilter(req,res,(a,b)->fail("must not reach controller"));
        assertEquals(403,res.getStatus());
    }
    @Test void wrongContentTypeRejected() throws Exception{
        var req=request("{}");req.setContentType("text/plain");var res=new MockHttpServletResponse();
        new PublicReviewFilter(60,false).doFilter(req,res,(a,b)->fail("must not reach controller"));
        assertEquals(415,res.getStatus());
    }
    @Test void rateLimitCannotBeBypassedByForwardedHeaderByDefault() throws Exception{
        var filter=new PublicReviewFilter(1,false);
        var first=request("{}");first.addHeader("X-Forwarded-For","192.0.2.1");
        filter.doFilter(first,new MockHttpServletResponse(),(a,b)->{});
        var second=request("{}");second.addHeader("X-Forwarded-For","192.0.2.2");var res=new MockHttpServletResponse();
        filter.doFilter(second,res,(a,b)->fail("must not reach controller"));
        assertEquals(429,res.getStatus());assertEquals("60",res.getHeader("Retry-After"));
    }
    @Test void limiterCapacityIsBounded(){
        var limiter=new PublicReviewFilter.WindowLimiter(2,1,Clock.fixed(Instant.EPOCH,ZoneOffset.UTC));
        assertTrue(limiter.allow("one"));assertTrue(limiter.allow("one"));assertFalse(limiter.allow("one"));assertFalse(limiter.allow("two"));
    }
    @Test void sharedBudgetAppliesAcrossClientAddresses() throws Exception{
        var filter=new PublicReviewFilter(60,false,1,16);
        var first=request("{}");first.setRemoteAddr("192.0.2.1");
        filter.doFilter(first,new MockHttpServletResponse(),(a,b)->{});
        var next=request("{}");next.setRemoteAddr("192.0.2.2");var res=new MockHttpServletResponse();
        filter.doFilter(next,res,(a,b)->fail("global cap must apply"));
        assertEquals(429,res.getStatus());
    }
    @Test void concurrencyLimitReleasesPermitAfterRequest() throws Exception{
        var filter=new PublicReviewFilter(60,false,240,1);
        filter.doFilter(request("{}"),new MockHttpServletResponse(),(a,b)->{
            var nested=new MockHttpServletResponse();
            filter.doFilter(request("{}"),nested,(c,d)->fail("inflight cap must apply"));
            assertEquals(503,nested.getStatus());
        });
        var accepted=new MockHttpServletResponse();
        filter.doFilter(request("{}"),accepted,(a,b)->b.getWriter().write("ok"));
        assertEquals("ok",accepted.getContentAsString());
    }
    @Test void sameSiteCrossOriginRequestsRejected() throws Exception{
        var req=request("{}");req.addHeader("Sec-Fetch-Site","same-site");
        var res=new MockHttpServletResponse();
        new PublicReviewFilter(60,false).doFilter(req,res,(a,b)->fail("must not reach controller"));
        assertEquals(403,res.getStatus());
    }
    @Test void additionalTransportAndResourceHeaders() throws Exception{
        var res=new MockHttpServletResponse();
        new PublicReviewFilter(60,false).doFilter(request("{}"),res,(a,b)->{});
        assertEquals("max-age=31536000",res.getHeader("Strict-Transport-Security"));
        assertEquals("same-origin",res.getHeader("Cross-Origin-Resource-Policy"));
    }
}
