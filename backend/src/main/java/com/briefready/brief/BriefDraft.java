package com.briefready.brief;
import java.util.List;
public record BriefDraft(String originalRequest, List<EvidenceItem> confirmedRequirements,
    List<EvidenceItem> ambiguities, List<String> missingDecisions, List<String> deliverables,
    List<String> clientQuestions, String mode, String clarification, List<Conflict> conflicts,
    DecisionGate decisionGate, String generationNote, List<EvidenceItem> deliverableEvidence, List<ResolvedAmbiguity> resolvedAmbiguities, List<DecisionItem> decisionLedger, List<AcceptanceItem> acceptanceChecks, List<ResolvedConflict> resolvedConflicts, List<String> resolutionIssues) {
    public record EvidenceItem(String text, String quote, String source, int start, int end) {}
    public record ResolvedAmbiguity(EvidenceItem original, EvidenceItem answer) {}
    public record DecisionItem(String id,String title,String status,String priority,String impact,String question,List<EvidenceItem> evidence) {
        /** Heuristic triage score, not a probability or an approval decision. */
        @com.fasterxml.jackson.annotation.JsonProperty("riskScore")
        public int riskScore() {
            if ("RECORDED".equals(status)) return 0;
            int base = switch (status) { case "CONFLICT" -> 75; case "OPEN" -> 40; default -> 0; };
            if (base == 0) return 0;
            int severity = switch (priority) { case "CRITICAL" -> 20; case "HIGH" -> 10; default -> 0; };
            return base + severity + (evidence.isEmpty() ? 0 : 5);
        }
        @com.fasterxml.jackson.annotation.JsonProperty("riskExplanation")
        public String riskExplanation() {
            if ("RECORDED".equals(status)) return "Recorded decision; no unresolved decision risk assigned.";
            if (!"OPEN".equals(status) && !"CONFLICT".equals(status)) return "Unclassified decision status; manual review required.";
            return status + " decision; " + priority + " priority; " + (evidence.isEmpty() ? "no source evidence" : "source evidence available") + ". Heuristic triage score, not a probability.";
        }
    }
    public record AcceptanceItem(EvidenceItem deliverable,String status,String suggestedCheck,String applicability,EvidenceItem linkedCriterion) {}
    public record ResolvedConflict(EvidenceItem kept,EvidenceItem superseded,EvidenceItem answer) {}
    public record Conflict(String question, EvidenceItem first, EvidenceItem second) {}
    public record DecisionGate(String status, int unresolved, String explanation) {}
}
