package com.briefready.brief;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;
class IndependentReviewTest {
    @Test void unicodeSourceIsRetainedExactly(){
        String source="  Create a résumé export 📄.\nThe portal must support Spanish labels.";
        var segments=SourceEvidence.segments(source,"");
        assertEquals(2,segments.size());
        for(var s:segments)assertEquals(s.quote(),source.substring(s.start(),s.end()));
    }
    @Test void aSinglePassCannotPromoteAnUnsupportedClaim(){
        var yes=new AiReviewClient.Label(true,true);
        var no=new AiReviewClient.Label(false,false);
        var a=new AiReviewClient.Review(Map.of(0,yes,1,yes),List.of());
        var b=new AiReviewClient.Review(Map.of(0,yes,1,no),List.of());
        var result=AiReviewClient.intersect(a,b);
        assertEquals(yes,result.labels().get(0));
        assertEquals(no,result.labels().get(1));
        assertEquals(no,AiReviewClient.intersect(b,a).labels().get(1));
    }
    @Test void contradictoryPassesCannotPromoteDisputedScope(){
        var yes=new AiReviewClient.Label(true,true);
        var no=new AiReviewClient.Label(false,false);
        var a=new AiReviewClient.Review(Map.of(0,yes,1,no),List.of());
        var b=new AiReviewClient.Review(Map.of(0,no,1,yes),List.of());
        var result=AiReviewClient.intersect(a,b);
        assertEquals(no,result.labels().get(0));
        assertEquals(no,result.labels().get(1));
    }
    @Test void conflictsFromEitherIndependentPassRemainVisible(){
        var yes=new AiReviewClient.Label(true,true);
        var labels=Map.of(0,yes,1,yes);
        var pair=new AiReviewClient.Pair(0,1);
        var a=new AiReviewClient.Review(labels,List.of(pair));
        var b=new AiReviewClient.Review(labels,List.of());
        assertEquals(List.of(pair),AiReviewClient.intersect(a,b).conflicts());
        assertEquals(List.of(pair),AiReviewClient.intersect(b,a).conflicts());
    }
}
