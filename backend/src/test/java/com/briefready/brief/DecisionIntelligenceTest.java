package com.briefready.brief;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DecisionIntelligenceTest {
    private final RuleBasedBriefService service=new RuleBasedBriefService(new AiReviewClient(new ObjectMapper(),"","openai/gpt-oss-120b"));
    private BriefDraft draft(String source){return service.generate(new BriefRequest(source,null,false));}
    private String status(BriefDraft d,String key){return d.decisionLedger().stream().filter(x->x.id().equals(key)).findFirst().orElseThrow().status();}
    @Test void calendarValidationRejectsImpossibleNamedDate(){
        assertEquals("OPEN",status(draft("Deadline: 31 February 2027"),"schedule"));
        assertEquals("RECORDED",status(draft("Deadline: 28 February 2027"),"schedule"));
        assertEquals("RECORDED",status(draft("Deadline: 29 Feb 2028"),"schedule"));
    }
    @Test void malformedBudgetIsNotRecorded(){
        assertEquals("OPEN",status(draft("Budget: 5,00 INR"),"budget"));
        assertEquals("OPEN",status(draft("Budget: 5000 INR extra"),"budget"));
        assertEquals("RECORDED",status(draft("Budget: 5,000 INR"),"budget"));
    }
    @Test void unassignedApproverRemainsOpen(){
        assertEquals("OPEN",status(draft("Approver: someone"),"approver"));
        assertEquals("RECORDED",status(draft("Approver: Product owner"),"approver"));
    }
    @Test void subjectiveCriterionCannotCloseDecision(){
        var d=draft("Build a contact form.\nAcceptance criteria: looks good");
        assertEquals("OPEN",status(d,"acceptance"));
        assertEquals("NEEDS_CLARIFICATION",d.decisionGate().status());
    }
    @Test void acceptanceSuggestionsAreFeatureSpecificAndUnapproved(){
        var d=draft("Build a contact form.\nThe app must include login.\nThe portal must include search.");
        assertEquals(3,d.acceptanceChecks().size());
        assertTrue(d.acceptanceChecks().get(0).suggestedCheck().contains("valid form"));
        assertTrue(d.acceptanceChecks().get(1).suggestedCheck().contains("invalid credentials"));
        assertTrue(d.acceptanceChecks().get(2).suggestedCheck().contains("no-result query"));
        assertTrue(d.acceptanceChecks().stream().allMatch(x->x.status().equals("REVIEW_REQUIRED")&&x.linkedCriterion()==null));
    }
    @Test void dependencyRequiresOwnerDateAndCompletionEvidence(){
        var d=draft("Build a dashboard.\nDelivery depends on client data.");
        var dep=d.decisionLedger().stream().filter(x->x.id().startsWith("dependency-")).findFirst().orElseThrow();
        assertEquals("OPEN",dep.status());
        assertTrue(dep.question().contains("owns"));
        assertTrue(dep.question().contains("evidence"));
        assertEquals("Delivery depends on client data.",dep.evidence().getFirst().quote());
    }
}
