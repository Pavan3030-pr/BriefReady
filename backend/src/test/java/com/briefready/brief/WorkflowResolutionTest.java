package com.briefready.brief;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class WorkflowResolutionTest {
    private final RuleBasedBriefService service=new RuleBasedBriefService(new AiReviewClient(new ObjectMapper(),"","openai/gpt-oss-120b"));
    private static final String YES="The app must include login.",NO="The app must not include login.", SOURCE=YES+" "+NO;
    private BriefDraft resolve(String original,String answer,int keep,int remove){
        return service.generate(new BriefRequest(original,answer,false,null,List.of(new BriefRequest.ConflictChoice(keep,remove,0)),null));
    }
    @Test void exactClientRestatementRetiresOnlyOppositeStatement(){
        var d=resolve(SOURCE,YES,0,YES.length()+1);
        assertEquals(SOURCE,d.originalRequest());assertTrue(d.conflicts().isEmpty());
        assertEquals(1,d.resolvedConflicts().size());assertEquals(NO,d.resolvedConflicts().getFirst().superseded().quote());
        assertEquals(YES,d.resolvedConflicts().getFirst().answer().quote());
        assertTrue(d.confirmedRequirements().stream().noneMatch(x->x.quote().equals(NO)));
        assertEquals(List.of(YES),d.deliverables());
    }
    @Test void unrelatedAnswerCannotRetireConflict(){
        var d=resolve(SOURCE,"Build a dashboard.",0,YES.length()+1);
        assertFalse(d.conflicts().isEmpty());assertTrue(d.resolvedConflicts().isEmpty());assertFalse(d.resolutionIssues().isEmpty());
    }
    @Test void overlappingConflictCannotBePartiallyRetired(){
        var d=resolve(SOURCE+" "+NO,YES,0,YES.length()+1);
        assertFalse(d.conflicts().isEmpty());assertTrue(d.resolvedConflicts().isEmpty());
    }
    @Test void missingOffsetCannotResolveConflict(){
        var d=resolve(SOURCE,YES,1,YES.length()+1);
        assertFalse(d.conflicts().isEmpty());assertTrue(d.resolvedConflicts().isEmpty());
    }
    @Test void explicitCriterionIsLinkedWithOriginalEvidence(){
        String output="Build a contact form.",criterion="Acceptance criteria: form submits successfully";
        var d=service.generate(new BriefRequest(output,criterion,false,null,null,
            List.of(new BriefRequest.CriterionLink("REQUEST",0,"CLARIFICATION",0))));
        var check=d.acceptanceChecks().getFirst();
        assertEquals("CLIENT_CRITERION_LINKED",check.status());assertEquals(criterion,check.linkedCriterion().quote());
        assertEquals("CLARIFICATION",check.linkedCriterion().source());assertTrue(d.resolutionIssues().isEmpty());
    }
    @Test void ordinaryRequirementCannotMasqueradeAsCriterion(){
        var d=service.generate(new BriefRequest("Build a contact form.","Build a dashboard.",false,null,null,
            List.of(new BriefRequest.CriterionLink("REQUEST",0,"CLARIFICATION",0))));
        assertNull(d.acceptanceChecks().getFirst().linkedCriterion());assertFalse(d.resolutionIssues().isEmpty());
        assertEquals("NEEDS_CLARIFICATION",d.decisionGate().status());
    }
    @Test void repeatedCriterionLinksDoNotSilentlyOverride(){
        var link=new BriefRequest.CriterionLink("REQUEST",0,"CLARIFICATION",0);
        var d=service.generate(new BriefRequest("Build a contact form.","Acceptance criteria: form submits successfully",false,null,null,List.of(link,link)));
        assertEquals("CLIENT_CRITERION_LINKED",d.acceptanceChecks().getFirst().status());
        assertFalse(d.resolutionIssues().isEmpty());
    }
}
