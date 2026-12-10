package com.briefready.web;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.ByteBuffer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.CharacterCodingException;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.Semaphore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Bounded public API; no client text or raw addresses are persisted or logged. */
@Component
public class PublicReviewFilter extends OncePerRequestFilter {
    static final int MAX_BODY=128*1024;
    static final int MAX_PROJECT_BODY=1024*1024;
    private final WindowLimiter limiter,globalLimiter;
    private final Semaphore inFlight;
    private final boolean trustForwarded;
    private final ReviewDiagnostics diagnostics;
    private final Semaphore workspaceInFlight=new Semaphore(8);
    private final WindowLimiter workspaceBudget=new WindowLimiter(300,1,Clock.systemUTC());
    private final WorkspaceDiagnostics workspaceDiagnostics=new WorkspaceDiagnostics();
    public PublicReviewFilter(int limit,boolean trustForwarded){this(limit,trustForwarded,240,16);}
    public PublicReviewFilter(int limit,boolean trustForwarded,int globalLimit,int concurrentLimit){this(limit,trustForwarded,globalLimit,concurrentLimit,new ReviewDiagnostics());}
    @Autowired
    public PublicReviewFilter(@Value("${briefready.request-limit:60}") int limit,
                              @Value("${briefready.trust-forwarded:false}") boolean trustForwarded,
                              @Value("${briefready.global-request-limit:240}") int globalLimit,
                              @Value("${briefready.max-inflight-reviews:16}") int concurrentLimit,ReviewDiagnostics diagnostics){
        this(limit,trustForwarded,globalLimit,concurrentLimit,diagnostics,Clock.systemUTC());
    }
    PublicReviewFilter(int limit,boolean trustForwarded,int globalLimit,int concurrentLimit,ReviewDiagnostics diagnostics,Clock clock){
        this.limiter=new WindowLimiter(Math.max(1,limit),4096,clock);
        this.globalLimiter=new WindowLimiter(Math.max(1,globalLimit),1,clock);
        this.inFlight=new Semaphore(Math.max(1,concurrentLimit));
        this.trustForwarded=trustForwarded;this.diagnostics=diagnostics;
    }
    @Override protected void doFilterInternal(HttpServletRequest req,HttpServletResponse res,FilterChain chain)
        throws ServletException,IOException {
        res.setHeader("X-Content-Type-Options","nosniff");
        res.setHeader("Strict-Transport-Security","max-age=31536000");
        res.setHeader("Cross-Origin-Resource-Policy","same-origin");
        res.setHeader("X-Frame-Options","DENY");
        res.setHeader("Referrer-Policy","no-referrer");
        res.setHeader("Permissions-Policy","camera=(), microphone=(), geolocation=()");
        res.setHeader("Content-Security-Policy","default-src 'self'; script-src 'self'; style-src 'self'; img-src 'self' data:; font-src 'self'; connect-src 'self'; object-src 'none'; base-uri 'none'; frame-ancestors 'none'; form-action 'self'");
        String path=req.getRequestURI();
        if(path.startsWith("/api/"))res.setHeader("Cache-Control","no-store");
        else if("GET".equals(req.getMethod())||"HEAD".equals(req.getMethod())){
            // Vite output is content-hashed; do not cache a changing app shell as immutable.
            if(path.matches("^/assets/[^/]+-[A-Za-z0-9_-]{8,}\\.(?:js|css|svg|woff2|png|webp)$"))
                res.setHeader("Cache-Control","public, max-age=31536000, immutable");
            else if(path.equals("/")||path.equals("/index.html"))
                res.setHeader("Cache-Control","no-cache");
        }
        if(path.startsWith("/api/v1/projects")||path.startsWith("/api/v1/accounts")){
            String site=req.getHeader("Sec-Fetch-Site");
            if("cross-site".equalsIgnoreCase(site)||"same-site".equalsIgnoreCase(site)){reject(res,403,"Cross-site workspace requests are not accepted.");return;}
            String method=req.getMethod();
            if("PUT".equals(method)&&!path.matches("/api/v1/projects/[0-9a-fA-F-]{36}")){reject(res,404,"Unknown workspace endpoint.");return;}
            if("DELETE".equals(method)&&!path.matches("/api/v1/projects/[0-9a-fA-F-]{36}(?:/members/[0-9a-fA-F-]{36})?")){reject(res,404,"Unknown workspace endpoint.");return;}
            if(!workspaceBudget.allow("global")){res.setHeader("Retry-After","60");reject(res,429,"Workspace request budget reached.");return;}
            if(!workspaceInFlight.tryAcquire()){res.setHeader("Retry-After","2");reject(res,503,"Workspace busy.");return;}
            long started=System.nanoTime();boolean failed=false;
            try{route(req,res,chain,path);}
            catch(ServletException|IOException|RuntimeException|Error e){failed=true;throw e;}
            finally{workspaceInFlight.release();workspaceDiagnostics.record(failed?500:res.getStatus(),System.nanoTime()-started);}
            return;
        }
        route(req,res,chain,path);
    }
    private void route(HttpServletRequest req,HttpServletResponse res,FilterChain chain,String path)throws ServletException,IOException{
        // Reject noncanonical mutation endpoints before routing. Reject noncanonical aliases
        // before routing, so matrix parameters, encoded paths and duplicate slashes
        // cannot reach a normalized controller mapping without the review safeguards.
        if("PUT".equals(req.getMethod())&&path.matches("/api/v1/projects/[0-9a-fA-F-]{36}")){handleReview(req,res,chain);return;}
        if(!"POST".equals(req.getMethod())){chain.doFilter(req,res);return;}
        res.setHeader("Cache-Control","no-store");
        if(path.equals("/api/v1/accounts/logout")){chain.doFilter(req,res);return;}
        if(path.matches("/api/v1/projects/[0-9a-fA-F-]{36}/(?:members|decisions)")){handleReview(req,res,chain);return;}
        if(path.equals("/api/v1/accounts/login")||path.equals("/api/v1/accounts/register")||path.equals("/api/v1/accounts/password")||path.equals("/api/v1/accounts/delete")||path.equals("/api/v1/projects")){handleReview(req,res,chain);return;}
        if(!"/api/v1/briefs".equals(path)){reject(res,404,"Unknown review endpoint.");return;}
        long started=diagnostics.begin();
        boolean failed=false;
        try{handleReview(req,res,chain);}
        catch(ServletException|IOException|RuntimeException|Error error){failed=true;throw error;}
        finally{
            Object outcome=req.getAttribute(ReviewDiagnostics.OUTCOME_ATTRIBUTE);
            diagnostics.finish(started,failed?500:res.getStatus(),outcome instanceof ReviewDiagnostics.Mode mode?mode:null);
        }
    }
    private void handleReview(HttpServletRequest req,HttpServletResponse res,FilterChain chain)throws ServletException,IOException{
        String encoding=req.getHeader("Content-Encoding");
        if(encoding!=null&&!encoding.equalsIgnoreCase("identity")){reject(res,415,"Compressed review requests are not accepted.");return;}
        String fetchSite=req.getHeader("Sec-Fetch-Site");
        if("cross-site".equalsIgnoreCase(fetchSite)||"same-site".equalsIgnoreCase(fetchSite)){reject(res,403,"Cross-site review requests are not accepted.");return;}
        String contentType=req.getContentType();
        if(contentType==null||!contentType.split(";",2)[0].trim().equalsIgnoreCase("application/json")){
            reject(res,415,"Send the request as application/json.");return;
        }
        String charset=req.getCharacterEncoding();
        if(charset!=null&&!charset.equalsIgnoreCase("UTF-8")&&!charset.equalsIgnoreCase("UTF8")){
            reject(res,415,"Send JSON encoded as UTF-8.");return;
        }
        int maxBody=req.getRequestURI().startsWith("/api/v1/projects")?MAX_PROJECT_BODY:MAX_BODY;
        if(req.getContentLengthLong()>maxBody){reject(res,413,"Request body is too large.");return;}
        String client=req.getRemoteAddr();
        if(trustForwarded){
            // Only enable behind a trusted ingress that overwrites X-Forwarded-For.
            String header=req.getHeader("X-Forwarded-For");
            if(header!=null&&!header.isBlank()&&header.length()<512)client=header.split(",")[0].trim();
        }
        if(!limiter.allow(client)){res.setHeader("Retry-After","60");reject(res,429,"Too many reviews. Please retry in a minute.");return;}
        if(!globalLimiter.allow("global")){
            res.setHeader("Retry-After","60");reject(res,429,"Service request budget reached. Please retry in a minute.");return;
        }
        if(!inFlight.tryAcquire()){
            res.setHeader("Retry-After","2");reject(res,503,"Review service is busy. Please retry shortly.");return;
        }
        try {
            byte[] body=req.getInputStream().readNBytes(maxBody+1);
            if(body.length>maxBody){reject(res,413,"Request body is too large.");return;}
            try{
                // Reject malformed UTF-8 and raw NUL (including UTF-16/32 JSON).
                var decoded=StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(body));
                for(int i=0;i<decoded.length();i++)if(decoded.charAt(i)==0){
                    reject(res,400,"Send valid UTF-8 JSON.");return;
                }
            }catch(CharacterCodingException invalid){reject(res,400,"Send valid UTF-8 JSON.");return;}
            chain.doFilter(new CachedBody(req,body),res);
        }finally{inFlight.release();}
    }
    private static void reject(HttpServletResponse response,int status,String message)throws IOException{
        response.setStatus(status);response.setContentType("application/json");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write("{\"error\":\""+message+"\"}");
    }
    static final class WindowLimiter{
        private record Window(long minute,int count){}
        private final int limit,capacity;private final Clock clock;
        private final Map<String,Window> clients=new LinkedHashMap<>();
        private long lastMinute=Long.MIN_VALUE;
        WindowLimiter(int limit,int capacity,Clock clock){this.limit=limit;this.capacity=capacity;this.clock=clock;}
        synchronized boolean allow(String client){
            long minute=Math.max(lastMinute,Math.floorDiv(clock.millis(),60000));
            lastMinute=minute;
            Window previous=clients.get(client);
            if(previous==null||previous.minute()!=minute){
                if(clients.size()>=capacity){clients.entrySet().removeIf(e->e.getValue().minute()!=minute);}
                if(!clients.containsKey(client)&&clients.size()>=capacity)return false;
                clients.put(client,new Window(minute,1));return true;
            }
            if(previous.count()>=limit)return false;
            clients.put(client,new Window(minute,previous.count()+1));return true;
        }
    }
    private static final class CachedBody extends HttpServletRequestWrapper{
        private final byte[] bytes;
        CachedBody(HttpServletRequest request,byte[] bytes){super(request);this.bytes=bytes;}
        @Override public int getContentLength(){return bytes.length;}
        @Override public long getContentLengthLong(){return bytes.length;}
        @Override public ServletInputStream getInputStream(){
            var in=new ByteArrayInputStream(bytes);
            return new ServletInputStream(){
                @Override public int read(){return in.read();}
                @Override public int read(byte[] b,int off,int len){return in.read(b,off,len);}
                @Override public boolean isFinished(){return in.available()==0;}
                @Override public boolean isReady(){return true;}
                @Override public void setReadListener(ReadListener listener){throw new UnsupportedOperationException("Synchronous request only");}
            };
        }
        @Override public BufferedReader getReader(){return new BufferedReader(new InputStreamReader(getInputStream(),StandardCharsets.UTF_8));}
    }
}
