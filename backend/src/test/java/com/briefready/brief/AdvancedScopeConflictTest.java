package com.briefready.brief;
import org.junit.jupiter.api.Test;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
class AdvancedScopeConflictTest {
    private final RuleBasedBriefService service=new RuleBasedBriefService(new AiReviewClient(new ObjectMapper(),"","openai/gpt-oss-120b"));
    private BriefDraft draft(String request){return service.generate(new BriefRequest(request,null,false));}
    @Test void boundsConflictOnlyWhenDisjoint(){
        assertFalse(draft("The portal must have at least 5 pages. The portal must have at most 3 pages.").conflicts().isEmpty());
        assertTrue(draft("The portal must have at least 3 pages. The portal must have at most 5 pages.").conflicts().isEmpty());
    }
    @Test void durationNormalizationIsExact(){
        assertFalse(draft("The API must respond within 200 ms. The API must respond in at least 1 second.").conflicts().isEmpty());
        assertTrue(draft("The API must respond in exactly 1000 ms. The API must respond in exactly 1 second.").conflicts().isEmpty());
        assertTrue(draft("The API must respond in exactly 1000 ms. The API must load in exactly 2 seconds.").conflicts().isEmpty());
    }
    @Test void allCompetingStatementsMustBeExplicitlySelected(){
        String a="The portal must have exactly 5 pages.",b="The portal must have exactly 3 pages.",c="The portal must have exactly 7 pages.",source=a+" "+b+" "+c;
        var first=new BriefRequest.ConflictChoice(0,source.indexOf(b),0);
        var second=new BriefRequest.ConflictChoice(0,source.indexOf(c),0);
        var incomplete=service.generate(new BriefRequest(source,a,false,null,List.of(first),null));
        assertTrue(incomplete.resolvedConflicts().isEmpty());
        assertFalse(incomplete.conflicts().isEmpty());
        var complete=service.generate(new BriefRequest(source,a,false,null,List.of(first,second),null));
        assertEquals(2,complete.resolvedConflicts().size());
        assertTrue(complete.conflicts().isEmpty());
        assertEquals(source,complete.originalRequest());
    }
    @Test void duplicateSelectionsFailAtomically(){
        String a="The portal must have exactly 5 pages.",b="The portal must have exactly 3 pages.",source=a+" "+b;
        var choice=new BriefRequest.ConflictChoice(0,source.indexOf(b),0);
        var d=service.generate(new BriefRequest(source,a,false,null,List.of(choice,choice),null));
        assertTrue(d.resolvedConflicts().isEmpty());
        assertFalse(d.conflicts().isEmpty());
    }
}
