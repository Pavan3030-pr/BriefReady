package com.briefready.brief;
import java.util.*;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
@Service
public class RuleBasedBriefService {
    private static final Pattern VAGUE = Pattern.compile("\\b(asap|soon|modern|nice|simple|fast|easy|flexible|affordable|etc|maybe|similar|best|quickly|scalable|secure|professional)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern EXPLICIT = Pattern.compile("\\b(must|shall|required|needs to|need to)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern UNCERTAIN = Pattern.compile("\\b(not|never|unless|except|if|either|or|might|could|should|optional|would|whether|without)\\b", Pattern.CASE_INSENSITIVE);
    public BriefDraft generate(String source) {
        var confirmed = new ArrayList<BriefDraft.EvidenceItem>();
        var unclear = new ArrayList<BriefDraft.EvidenceItem>();
        var questions = new LinkedHashSet<String>();
        for (String piece : source.split("(?<=[.!?])\\s+|[\\r\\n]+")) {
            String quote = piece.strip();
            if (quote.isEmpty()) continue;
            if (EXPLICIT.matcher(quote).find() && !VAGUE.matcher(quote).find()
                    && !UNCERTAIN.matcher(quote).find() && !quote.contains("?")) {
                confirmed.add(new BriefDraft.EvidenceItem(quote, quote));
            } else {
                unclear.add(new BriefDraft.EvidenceItem("Clarify the intended outcome and acceptance criteria.", quote));
                questions.add("What exactly should be delivered for: " + quote);
            }
        }
        var missing = new ArrayList<String>();
        String lower = source.toLowerCase(Locale.ROOT);
        if (!lower.matches("(?s).*\\b(deadline|due|by|timeline|date)\\b.*")) {
            missing.add("Confirm delivery date and milestones.");
            questions.add("What is the required delivery date?");
        }
        if (!lower.matches("(?s).*\\b(budget|cost|price)\\b.*")) {
            missing.add("Confirm budget and commercial constraints.");
            questions.add("What is the approved budget?");
        }
        missing.add("Review acceptance criteria and final approver.");
        questions.add("Who approves deliverables, and what are the acceptance criteria?");
        return new BriefDraft(source,List.copyOf(confirmed),List.copyOf(unclear),
            List.copyOf(missing),List.of(),List.copyOf(questions),"RULE_BASED_DRAFT");
    }
}
