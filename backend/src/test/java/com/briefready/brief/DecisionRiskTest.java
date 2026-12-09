package com.briefready.brief;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DecisionRiskTest {
    private BriefDraft.DecisionItem item(String status, String priority, boolean evidence) {
        return new BriefDraft.DecisionItem("test", "Decision", status, priority, "Impact", "Question",
            evidence ? List.of(new BriefDraft.EvidenceItem("Budget pending", "Budget pending", "original", 0, 14)) : List.of());
    }

    @Test void scoresReflectStatusPriorityAndEvidence() {
        assertEquals(100, item("CONFLICT", "CRITICAL", true).riskScore());
        assertEquals(90, item("CONFLICT", "HIGH", true).riskScore());
        assertEquals(65, item("OPEN", "CRITICAL", true).riskScore());
        assertEquals(60, item("OPEN", "CRITICAL", false).riskScore());
        assertEquals(55, item("OPEN", "HIGH", true).riskScore());
        assertEquals(0, item("RECORDED", "CRITICAL", true).riskScore());
    }

    @Test void allKnownScoresAreBoundedAndDeterministic() {
        for (String status : List.of("CONFLICT", "OPEN", "RECORDED"))
            for (String priority : List.of("CRITICAL", "HIGH", "LOW"))
                for (boolean evidence : List.of(true, false)) {
                    var decision = item(status, priority, evidence);
                    assertTrue(decision.riskScore() >= 0 && decision.riskScore() <= 100);
                    assertEquals(decision.riskScore(), item(status, priority, evidence).riskScore());
                }
    }

    @Test void explanationsDistinguishEvidenceAndRecordedStatus() {
        assertTrue(item("OPEN", "HIGH", false).riskExplanation().contains("no source evidence"));
        assertTrue(item("OPEN", "HIGH", true).riskExplanation().contains("source evidence available"));
        assertTrue(item("RECORDED", "HIGH", true).riskExplanation().contains("Recorded decision"));
        assertTrue(item("UNKNOWN", "HIGH", true).riskExplanation().contains("manual review"));
    }

    @Test void apiSerializesScoreAndExplanation() throws Exception {
        var json = new ObjectMapper().readTree(new ObjectMapper().writeValueAsString(item("OPEN", "HIGH", true)));
        assertEquals(55, json.path("riskScore").asInt(-1));
        assertTrue(json.path("riskExplanation").asText().contains("not a probability"));
        assertEquals("OPEN", json.path("status").asText());
        assertEquals(1, json.path("evidence").size());
    }
}
