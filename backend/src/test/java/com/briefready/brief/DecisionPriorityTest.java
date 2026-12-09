package com.briefready.brief;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DecisionPriorityTest {
    private static BriefDraft.EvidenceItem evidence(String quote) {
        return new BriefDraft.EvidenceItem(quote, quote, "request", 0, quote.length());
    }

    @Test
    void conflictingAcceptancePrecedesOpenCriticalDecisions() {
        var first = evidence("Acceptance criteria: export ten records");
        var second = evidence("Acceptance criteria: export twenty records");
        var conflict = new BriefDraft.Conflict("Which criterion applies?", first, second);
        var ledger = DecisionLedger.build(List.of(first, second), List.of(), List.of(conflict), List.of());
        assertEquals(List.of("acceptance", "schedule", "budget", "approver"),
            ledger.stream().map(BriefDraft.DecisionItem::id).toList());
        assertEquals("CONFLICT", ledger.getFirst().status());
        assertEquals(List.of(first, second), ledger.getFirst().evidence());
    }

    @Test
    void recordedCriticalDecisionFollowsAllOpenDecisions() {
        var budget = evidence("Budget: USD 500");
        var ledger = DecisionLedger.build(List.of(budget), List.of(), List.of(), List.of());
        assertEquals(List.of("schedule", "acceptance", "approver", "budget"),
            ledger.stream().map(BriefDraft.DecisionItem::id).toList());
        assertEquals("RECORDED", ledger.getLast().status());
        assertEquals(List.of(budget), ledger.getLast().evidence());
    }

    @Test
    void uncertainBudgetRemainsOpenDespiteRecordedAmount() {
        var budget = evidence("Budget: USD 500");
        var uncertainty = evidence("Budget is tentative");
        var ledger = DecisionLedger.build(List.of(budget), List.of(uncertainty), List.of(), List.of());
        var item = ledger.stream().filter(d -> d.id().equals("budget")).findFirst().orElseThrow();
        assertEquals("OPEN", item.status());
        assertEquals(List.of(budget, uncertainty), item.evidence());
    }

    @Test
    void emptyEvidenceProducesStableOpenDecisionOrder() {
        var ledger = DecisionLedger.build(List.of(), List.of(), List.of(), List.of());
        assertEquals(List.of("schedule", "budget", "acceptance", "approver"),
            ledger.stream().map(BriefDraft.DecisionItem::id).toList());
        assertTrue(ledger.stream().allMatch(d -> d.status().equals("OPEN") && d.evidence().isEmpty()));
    }
    @Test
    void evidenceBackedOpenDecisionPrecedesMissingPeer() {
        var uncertainty = evidence("Budget is tentative");
        var ledger = DecisionLedger.build(List.of(), List.of(uncertainty), List.of(), List.of());
        assertEquals("budget", ledger.getFirst().id());
        assertTrue(ledger.getFirst().impact().contains("incomplete or uncertain"));
        assertTrue(ledger.get(1).impact().contains("No confirmed source value"));
        assertEquals(List.of(uncertainty), ledger.getFirst().evidence());
    }
}
