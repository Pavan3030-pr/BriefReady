package com.briefready.brief;

import org.junit.jupiter.api.Test;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class ClientQuestionsTest {
    private final RuleBasedBriefService service=new RuleBasedBriefService(new AiReviewClient(new ObjectMapper(),"","openai/gpt-oss-120b"));
    private List<String> questions(String source){return service.generate(new BriefRequest(source,null,false)).clientQuestions();}
    @Test void compoundAmbiguityGetsDistinctActionableQuestions(){
        var q=questions("Make it fast and secure.");
        assertTrue(q.stream().anyMatch(x->x.contains("maximum response time")));
        assertTrue(q.stream().anyMatch(x->x.contains("which roles may access")));
        assertTrue(q.stream().noneMatch(x->x.startsWith("What exactly")));
    }
    @Test void commercialDecisionsPrecedeDesignQuestions(){
        var q=questions("Make it modern.");
        assertTrue(q.getFirst().contains("delivery date"));
        assertTrue(q.get(1).contains("approved budget"));
    }
    @Test void unresolvedConflictPrecedesCommercialDecisions(){
        var q=questions("The app must include login. The app must not include login.");
        assertTrue(q.getFirst().startsWith("Which requirement takes precedence"));
        assertTrue(q.stream().noneMatch(x->x.startsWith("Which users need access")));
    }
    @Test void duplicatesAndStandaloneDecisionOverlapAreRemoved(){
        var q=questions("Make it fast. Make it fast. Budget is flexible.");
        assertEquals(1,q.stream().filter(x->x.contains("maximum response time")).count());
        assertEquals(1,q.stream().filter(x->x.contains("Budget is flexible.")).count());
        assertTrue(q.stream().noneMatch(x->x.contains("spending limit and currency")));
    }
    @Test void confirmedDecisionIsNotAskedAgain(){
        var q=questions("Budget: 5000 INR\nDeadline: 2027-01-15\nApprover: Product owner");
        assertTrue(q.stream().noneMatch(x->x.contains("approved budget and currency")||x.contains("agreed delivery date")||x.contains("Who approves")));
    }
    @Test void explicitResolutionRemovesTheOriginalPrompt(){
        var d=service.generate(new BriefRequest("Make it modern.","The portal must include a two-column layout.",false,List.of(new BriefRequest.Resolution(0,0))));
        assertEquals(1,d.resolvedAmbiguities().size());
        assertTrue(d.clientQuestions().stream().noneMatch(x->x.contains("Make it modern.")));
    }
    @Test void budgetConditionalFeatureRetainsItsOwnScopeQuestion(){
        var q=questions("The portal must support chat if budget permits.");
        assertTrue(q.stream().anyMatch(x->x.contains("Which option is in scope")));
    }
}
