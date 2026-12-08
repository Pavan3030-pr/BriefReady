package com.briefready.brief;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.Map;
@RestController
@RequestMapping("/api/v1")
public class BriefController {
    private final RuleBasedBriefService service;
    public BriefController(RuleBasedBriefService service){this.service=service;}
    @GetMapping("/health")
    public Map<String,Object> health(){return Map.of("status","ok","aiConfigured",service.aiConfigured(),"reviewPolicy","two-pass-independent-v2","releaseContract","m11-final-20261208-v1");}
    @PostMapping("/briefs")
    public ResponseEntity<BriefDraft> generate(@Valid @RequestBody BriefRequest request){
        var segments=SourceEvidence.segments(request.request(),request.clarification());
        if(segments.size()>200)throw new BriefApiErrors.TooManyExcerpts();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.generate(request,segments));
    }
}
