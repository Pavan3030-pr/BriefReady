package com.briefready.brief;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ScopeRelationshipsTest {
    private final RuleBasedBriefService service=new RuleBasedBriefService(new AiReviewClient(new ObjectMapper(),"","openai/gpt-oss-120b"));
    private BriefDraft review(String source){return service.generate(new BriefRequest(source,null,false));}
    @Test void explicitExclusiveDutyConflictsWithSecondProvider(){
        String text="The client must be the sole provider of content. The developer must supply the content.";
        var d=review(text);assertEquals(1,d.conflicts().size());assertTrue(d.confirmedRequirements().isEmpty());
        assertTrue(d.clientQuestions().getFirst().contains("responsible for content"));
        for(var c:d.conflicts())for(var i:List.of(c.first(),c.second()))assertEquals(i.quote(),text.substring(i.start(),i.end()));
    }
    @Test void sharedDutiesAndDifferentResourcesAreNotConflicts(){
        for(String text:List.of("The client will provide the content. The developer must supply the content.",
            "The client must be the sole owner of content. The developer must own the domain name.",
            "The client must own the content. The developer must provide the content.")){
            var d=review(text);assertTrue(d.conflicts().isEmpty(),text);assertEquals(2,d.confirmedRequirements().size(),text);assertTrue(d.deliverables().isEmpty(),text);
        }
    }
    @Test void explicitNegativeDutyUsesSameActorAndVerbAliases(){
        var d=review("We will provide the content. The customer must not supply the content.");
        assertEquals(1,d.conflicts().size());assertTrue(d.confirmedRequirements().isEmpty());
    }
    @Test void conditionalDutyIsNotDefiniteConflict(){
        var d=review("The client must be the sole provider of content. The developer must supply the content if approved.");
        assertTrue(d.conflicts().isEmpty());assertEquals(1,d.confirmedRequirements().size());assertEquals(1,d.ambiguities().size());
    }
    @Test void opposingMilestoneOrderConflictsButEquivalentOrderDoesNot(){
        var d=review("Testing must occur before deployment. Deployment must happen before testing.");
        assertEquals(1,d.conflicts().size());assertTrue(d.confirmedRequirements().isEmpty());assertTrue(d.clientQuestions().getFirst().contains("Which milestone must happen first"));
        var same=review("Testing must occur before deployment. Deployment must happen after testing.");
        assertTrue(same.conflicts().isEmpty());assertEquals(2,same.confirmedRequirements().size());assertTrue(same.deliverables().isEmpty());
    }
    @Test void newOwnershipConflictResolvesOnlyAfterExactRestatement(){
        String a="The client must be the sole provider of content.",b="The developer must supply the content.",source=a+" "+b;
        var choice=new BriefRequest.ConflictChoice(0,source.indexOf(b),0);
        var wrong=service.generate(new BriefRequest(source,"Build a dashboard.",false,null,List.of(choice),null));
        assertEquals(1,wrong.conflicts().size());assertTrue(wrong.resolvedConflicts().isEmpty());
        var resolved=service.generate(new BriefRequest(source,a,false,null,List.of(choice),null));
        assertTrue(resolved.conflicts().isEmpty());assertEquals(1,resolved.resolvedConflicts().size());assertEquals(source,resolved.originalRequest());assertTrue(resolved.deliverables().isEmpty());
    }
}
