package com.briefready.brief;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class EvidenceLockTest {
    private final RuleBasedBriefService service=new RuleBasedBriefService(new AiReviewClient(new ObjectMapper(),"","openai/gpt-oss-120b"));
    @Test void rejectsInventedOrMislocatedSourceSegments(){
        String input="Build a dashboard.";
        for(var item:List.of(new SourceEvidence.Segment(0,"Build an admin portal.","REQUEST",0,input.length()),
            new SourceEvidence.Segment(0,input,"CLARIFICATION",0,input.length()),
            new SourceEvidence.Segment(0,input,"REQUEST",1,input.length()))){
            assertThrows(EvidenceLock.InvalidEvidence.class,()->service.generate(new BriefRequest(input,null,false),List.of(item)));
        }
    }
    @Test void rejectsUnknownSourceAndSurrogateBoundary(){
        String input="🚀";
        for(var item:List.of(new SourceEvidence.Segment(0,input,"UNKNOWN",0,input.length()),
            new SourceEvidence.Segment(0,input.substring(0,1),"REQUEST",0,1))){
            assertThrows(EvidenceLock.InvalidEvidence.class,()->service.generate(new BriefRequest(input,null,false),List.of(item)));
        }
    }
    @Test void websiteQualifierCannotBeResolvedWithUnrelatedDashboard(){
        String input="Build a modern five-page website ASAP.";
        var draft=service.generate(new BriefRequest(input,"The dashboard must use a two-column layout.",false,List.of(new BriefRequest.Resolution(input.indexOf("modern"),0))));
        assertTrue(draft.resolvedAmbiguities().isEmpty());
        assertTrue(draft.resolutionIssues().stream().anyMatch(x->x.contains("original website")));
    }
    @Test void correctWebsiteAnswerResolvesOnlyDesign(){
        String input="Build a modern five-page website ASAP.";
        var draft=service.generate(new BriefRequest(input,"The website must use a two-column layout.",false,List.of(new BriefRequest.Resolution(input.indexOf("modern"),0))));
        assertEquals(1,draft.resolvedAmbiguities().size());
        assertTrue(draft.ambiguities().stream().anyMatch(i->i.quote().equals("ASAP")));
        assertEquals("NEEDS_CLARIFICATION",draft.decisionGate().status());
    }
}
