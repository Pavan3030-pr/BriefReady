package com.briefready.brief;
import java.util.List;
public record BriefDraft(String originalRequest, List<EvidenceItem> confirmedRequirements,
    List<EvidenceItem> ambiguities, List<String> missingDecisions, List<String> deliverables,
    List<String> clientQuestions, String mode, String clarification, List<Conflict> conflicts,
    DecisionGate decisionGate, String generationNote, List<EvidenceItem> deliverableEvidence) {
    public record EvidenceItem(String text, String quote, String source, int start, int end) {}
    public record Conflict(String question, EvidenceItem first, EvidenceItem second) {}
    public record DecisionGate(String status, int unresolved, String explanation) {}
}
