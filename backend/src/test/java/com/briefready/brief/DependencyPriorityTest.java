package com.briefready.brief;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DependencyPriorityTest {
    private BriefDraft.DecisionItem dependency(String source) {
        return DecisionLedger.build(List.of(), List.of(), List.of(), SourceEvidence.segments(source, ""))
            .stream().filter(item -> item.id().startsWith("dependency-")).findFirst().orElseThrow();
    }

    @Test void explicitBlockersAreCritical() {
        for (String source : List.of("Delivery is blocked by client approval.", "Cannot deploy until access is granted.")) {
            var item = dependency(source);
            assertEquals("CRITICAL", item.priority());
            assertEquals(65, item.riskScore());
            assertTrue(item.impact().contains("explicitly"));
        }
    }

    @Test void ordinaryAndUncertainDependenciesRemainHigh() {
        for (String source : List.of("Delivery depends on feedback.", "Delivery might be blocked by approval.",
                "Delivery is not blocked by approval.", "Is delivery blocked by approval?")) {
            var item = dependency(source);
            assertEquals("HIGH", item.priority());
            assertEquals(55, item.riskScore());
        }
    }

    @Test void blockerEvidencePreservesExactSource() {
        String source = "Delivery is blocked by client approval.";
        var item = dependency(source);
        var evidence = item.evidence().getFirst();
        assertEquals("REQUEST", evidence.source());
        assertEquals(source, evidence.quote());
        assertEquals(source, source.substring(evidence.start(), evidence.end()));
        assertEquals("OPEN", item.status());
    }

    @Test void explicitBlockerPrecedesOrdinaryDependency() {
        var items = DecisionLedger.build(List.of(), List.of(), List.of(),
            SourceEvidence.segments("Delivery depends on feedback. Delivery is blocked by approval.", ""))
            .stream().filter(item -> item.id().startsWith("dependency-")).toList();
        assertEquals(2, items.size());
        assertEquals("CRITICAL", items.get(0).priority());
        assertEquals("HIGH", items.get(1).priority());
    }
}
