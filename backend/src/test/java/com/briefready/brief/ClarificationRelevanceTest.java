package com.briefready.brief;

import org.junit.jupiter.api.Test;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class ClarificationRelevanceTest {
    private final RuleBasedBriefService service=new RuleBasedBriefService(new AiReviewClient(new ObjectMapper(),"","openai/gpt-oss-120b"));
    private BriefDraft link(String source,String answer){
        return service.generate(new BriefRequest(source,answer,false,List.of(new BriefRequest.Resolution(0,0))));
    }
    @Test void unrelatedFeatureDoesNotResolveDesign(){
        var d=link("Make it modern.","Build a contact form.");
        assertTrue(d.resolvedAmbiguities().isEmpty());
        assertEquals("Make it modern.",d.ambiguities().getFirst().quote());
        assertTrue(d.resolutionIssues().getFirst().contains("design and usability"));
        assertEquals("NEEDS_CLARIFICATION",d.decisionGate().status());
    }
    @Test void concreteDesignCriterionCanResolve(){
        var d=link("Make it modern.","The portal must use a three-column layout.");
        assertEquals(1,d.resolvedAmbiguities().size());
        assertTrue(d.resolutionIssues().isEmpty());
    }
    @Test void partialAnswerCannotHideAnotherDimension(){
        var d=link("Make it fast and secure.","The API must respond within 200 ms.");
        assertTrue(d.resolvedAmbiguities().isEmpty());
        assertTrue(d.resolutionIssues().getFirst().contains("security"));
    }
    @Test void allKnownDimensionsMustBeAddressed(){
        assertEquals(1,link("Make it fast and secure.","The API must respond within 200 ms and use TLS 1.3.").resolvedAmbiguities().size());
    }
    @Test void differentFeatureCannotBorrowAThreshold(){
        assertTrue(link("Make the dashboard fast.","The API must respond within 200 ms.").resolvedAmbiguities().isEmpty());
        assertEquals(1,link("Make the dashboard fast.","The dashboard must respond within 200 ms.").resolvedAmbiguities().size());
    }
    @Test void optionalScopeStaysOpen(){
        assertTrue(link("The portal must support chat if budget permits.","The portal must support chat.").resolvedAmbiguities().isEmpty());
    }
    @Test void invalidOffsetsAndDuplicatesAreVisible(){
        var invalid=service.generate(new BriefRequest("Make it modern.","The app must use a three-column layout.",false,List.of(new BriefRequest.Resolution(1,0))));
        assertTrue(invalid.resolvedAmbiguities().isEmpty());
        assertFalse(invalid.resolutionIssues().isEmpty());
        var duplicate=service.generate(new BriefRequest("Make it modern.","The app must use a three-column layout.",false,List.of(new BriefRequest.Resolution(0,0),new BriefRequest.Resolution(0,0))));
        assertEquals(1,duplicate.resolvedAmbiguities().size());
        assertFalse(duplicate.resolutionIssues().isEmpty());
    }
}
