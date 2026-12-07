package com.briefready.brief;
import java.util.List;
public record BriefDraft(String originalRequest, List<EvidenceItem> confirmedRequirements,
    List<EvidenceItem> ambiguities, List<String> missingDecisions, List<String> deliverables,
    List<String> clientQuestions, String mode) {
    public record EvidenceItem(String text, String quote) {}
}
