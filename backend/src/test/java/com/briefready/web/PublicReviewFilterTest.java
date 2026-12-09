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
        var filter=new PublicReviewFilter(1,false,240,16,new ReviewDiagnostics(),Clock.fixed(Instant.EPOCH,ZoneOffset.UTC));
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
        var filter=new PublicReviewFilter(60,false,1,16,new ReviewDiagnostics(),Clock.fixed(Instant.EPOCH,ZoneOffset.UTC));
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

    @Test void noncanonicalPostPathsAreRejectedBeforeRouting() throws Exception{
        for(String path:new String[]{"/api/v1/briefs;version=1","/api/v1//briefs","/api/v1/%62riefs","/api/v1/briefs/","/unrelated"}){
            var req=new MockHttpServletRequest("POST",path);
            req.setContentType("application/json");req.setContent("{}".getBytes(StandardCharsets.UTF_8));
            var res=new MockHttpServletResponse();
            new PublicReviewFilter(60,false).doFilter(req,res,(a,b)->fail("noncanonical POST must not reach routing"));
            assertEquals(404,res.getStatus());assertEquals("no-store",res.getHeader("Cache-Control"));
        }
    }
    @Test void encodedAndNonUtf8RequestsAreRejected() throws Exception{
        var encoded=request("{}");encoded.addHeader("Content-Encoding","gzip");
        var res=new MockHttpServletResponse();
        new PublicReviewFilter(60,false).doFilter(encoded,res,(a,b)->fail("encoded body must be rejected"));
        assertEquals(415,res.getStatus());
        var nonUtf8=request("{}");nonUtf8.setCharacterEncoding("UTF-16");
        res=new MockHttpServletResponse();
        new PublicReviewFilter(60,false).doFilter(nonUtf8,res,(a,b)->fail("wrong encoding"));
        assertEquals(415,res.getStatus());
        var invalid=request("{}");invalid.setContent(new byte[]{(byte)0xc3,0x28});
        res=new MockHttpServletResponse();
        new PublicReviewFilter(60,false).doFilter(invalid,res,(a,b)->fail("malformed UTF-8"));
        assertEquals(400,res.getStatus());
        var nul=request("{}");nul.setContent(new byte[]{0,123,0,125});
        res=new MockHttpServletResponse();
        new PublicReviewFilter(60,false).doFilter(nul,res,(a,b)->fail("raw NUL"));
        assertEquals(400,res.getStatus());
    }
    @Test void rollingClockBackCannotReplenishRateBudget(){
        var now=new java.util.concurrent.atomic.AtomicLong(120000);
        Clock clock=new Clock(){
            public ZoneId getZone(){return ZoneOffset.UTC;}
            public Clock withZone(ZoneId zone){return this;}
            public Instant instant(){return Instant.ofEpochMilli(now.get());}
        };
        var limit=new PublicReviewFilter.WindowLimiter(1,4,clock);
        assertTrue(limit.allow("a"));now.set(60000);assertFalse(limit.allow("a"));
        now.set(180000);assertTrue(limit.allow("a"));
    }
    @Test void permitReleasedAfterDownstreamException() throws Exception{
        var filter=new PublicReviewFilter(60,false,240,1);
        assertThrows(jakarta.servlet.ServletException.class,()->filter.doFilter(request("{}"),new MockHttpServletResponse(),(a,b)->{throw new jakarta.servlet.ServletException("synthetic");}));
        var res=new MockHttpServletResponse();
        filter.doFilter(request("{}"),res,(a,b)->b.getWriter().write("ok"));
        assertEquals("ok",res.getContentAsString());
    }
    @Test void workspaceCrossSiteAndNoncanonicalMutationsRejected() throws Exception {
        String id="12345678-1234-1234-1234-123456789abc";
        for(String method:new String[]{"GET","DELETE","POST","PUT"}){
            var req=new MockHttpServletRequest(method,"/api/v1/projects/"+id);
            req.addHeader("Sec-Fetch-Site","cross-site");
            var res=new MockHttpServletResponse();
            new PublicReviewFilter(60,false).doFilter(req,res,(a,b)->fail("cross-site workspace request"));
            assertEquals(403,res.getStatus());
        }
        for(String method:new String[]{"PUT","DELETE"}){
            var req=new MockHttpServletRequest(method,"/api/v1/projects/"+id+";");
            var res=new MockHttpServletResponse();
            new PublicReviewFilter(60,false).doFilter(req,res,(a,b)->fail("noncanonical mutation"));
            assertEquals(404,res.getStatus());
        }
    }
    @Test void accountAndProjectPostsReachProtectedRouting() throws Exception{
        for(String path:new String[]{"/api/v1/accounts/login","/api/v1/accounts/register","/api/v1/projects"}){
            var req=new MockHttpServletRequest("POST",path);
            req.setContentType("application/json");req.setContent("{}".getBytes(StandardCharsets.UTF_8));
            var res=new MockHttpServletResponse();
            new PublicReviewFilter(60,false).doFilter(req,res,(a,b)->b.getWriter().write("ok"));
            assertEquals("ok",res.getContentAsString());
            req=new MockHttpServletRequest("POST",path);req.setContentType("application/json");req.addHeader("Sec-Fetch-Site","cross-site");
            res=new MockHttpServletResponse();
            new PublicReviewFilter(60,false).doFilter(req,res,(a,b)->fail("cross-site request"));
            assertEquals(403,res.getStatus());
        }
    }
}
