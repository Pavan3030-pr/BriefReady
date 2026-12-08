package com.briefready.brief;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RoundOneAlignmentTest {
    private final RuleBasedBriefService service=new RuleBasedBriefService(new AiReviewClient(new ObjectMapper(),"","openai/gpt-oss-120b"));
    private BriefDraft review(String text){return service.generate(new BriefRequest(text,null,false));}
    private List<String> confirmed(BriefDraft d){return d.confirmedRequirements().stream().map(BriefDraft.EvidenceItem::quote).toList();}
    private List<String> unclear(BriefDraft d){return d.ambiguities().stream().map(BriefDraft.EvidenceItem::quote).toList();}
    @Test void originalProposalDemonstration(){
        String text="Build a modern five-page website ASAP. Include online payments. We will provide the content.";
        var d=review(text);
        assertEquals(List.of("five-page website","Include online payments.","We will provide the content."),confirmed(d));
        assertEquals(List.of("modern","ASAP"),unclear(d));
        assertEquals(List.of("five-page website","Include online payments."),d.deliverables());
        assertEquals("NEEDS_CLARIFICATION",d.decisionGate().status());
        for(var item:java.util.stream.Stream.concat(d.confirmedRequirements().stream(),d.ambiguities().stream()).toList())
            assertEquals(item.quote(),text.substring(item.start(),item.end()));
        assertEquals(text,d.originalRequest());
    }
    @Test void exactSubspansHaveStableUtf16Offsets(){
        String text="🚀\n  Create a professional 12-page website soon.";
        var d=review(text);
        assertEquals(List.of("12-page website"),confirmed(d));
        assertEquals(List.of("🚀","professional","soon"),unclear(d));
        for(var item:d.confirmedRequirements())assertEquals(item.quote(),text.substring(item.start(),item.end()));
    }
    @Test void independentImperativesAreSeparatedWithoutRewriting(){
        var d=review("Build a dashboard and add CSV exports.");
        assertEquals(List.of("Build a dashboard","add CSV exports."),d.deliverables());
    }
    @Test void ambiguousOrNegativeContextNeverPartiallyPromotesScope(){
        for(String text:List.of("Build a modern five-page website ASAP if budget permits.","Do not build a modern five-page website ASAP.","Build a dashboard and add CSV exports if approved.","Build a dashboard or add CSV exports.","Build a modern website.","For example build a modern five-page website ASAP.")){
            assertTrue(review(text).confirmedRequirements().isEmpty(),text);
            assertEquals(List.of(text),unclear(review(text)),text);
        }
    }
    @Test void clientAndDeveloperInputOwnershipIsNotAnInventedDeliverable(){
        var d=review("The client will supply the images. The developer must provide the source data. Build a catalogue.");
        assertEquals(3,d.confirmedRequirements().size());assertEquals(List.of("Build a catalogue."),d.deliverables());
        assertTrue(review("The client might provide the content.").confirmedRequirements().isEmpty());
    }
    @Test void quantifiedFragmentCannotBypassKnownCountConflict(){
        var d=review("Build a modern five-page website ASAP. The site must have three pages.");
        assertEquals(1,d.conflicts().size());assertTrue(d.confirmedRequirements().isEmpty());
        assertEquals("five-page website",d.conflicts().getFirst().first().quote());
        assertEquals("The site must have three pages.",d.conflicts().getFirst().second().quote());
        assertTrue(review("Build a modern five-page website ASAP. Build a three-page website.").confirmedRequirements().isEmpty());
        assertTrue(review("Build a modern five-page website ASAP. The website must have 5 pages.").conflicts().isEmpty());
    }
}
