package com.briefready.brief;
import java.util.*;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
@Service
public class RuleBasedBriefService {
    private static final Pattern VAGUE=Pattern.compile("\\b(asap|soon|modern|nice|simple|fast|easy|flexible|affordable|etc|maybe|similar|best|quickly|scalable|secure|professional|reasonable|intuitive|somehow|approximately)\\b",Pattern.CASE_INSENSITIVE);
    private static final Pattern EXPLICIT=Pattern.compile("\\b(must|shall|required|needs? to|we need|we want|i need|i want|please (?:build|create|add|include|deliver|provide))\\b",Pattern.CASE_INSENSITIVE);
    private static final Pattern UNCERTAIN=Pattern.compile("\\b(unless|except|if|either|or|might|could|should|optional|would|whether|depending)\\b",Pattern.CASE_INSENSITIVE);
    private static final Pattern OUTPUT=Pattern.compile("\\b(include|build|create|develop|implement|provide|deliver|add|support|feature|enable|have|contain)\\b",Pattern.CASE_INSENSITIVE);
    private static final Pattern NEGATIVE=Pattern.compile("\\b(not|never|without|no|exclude|prohibit)\\b",Pattern.CASE_INSENSITIVE);
    private static final Pattern CONFLICT=Pattern.compile("^(.+?)\\s+(must|shall)\\s+(not\\s+)?(.+?)[.!]?$",Pattern.CASE_INSENSITIVE);
    private static final Pattern DIRECT_OUTPUT=Pattern.compile("\\b(?:we|i) (?:need|want) (?:a|an|the)\\s+\\S+",Pattern.CASE_INSENSITIVE);
    private static final Pattern DECISION_LINE=Pattern.compile("(?i)^(?:deadline|delivery date|due date|budget|approved cost|acceptance criteria|approver|approved by|sign-off by)\\s*(?:is|are|:|=|of|on)\\s*.+");
    private final AiReviewClient ai;
    public RuleBasedBriefService(AiReviewClient ai){this.ai=ai;}
    boolean aiConfigured(){return ai.configured();}
    public BriefDraft generate(BriefRequest input){
        String original=input.request(),clarification=Objects.requireNonNullElse(input.clarification(),"");
        var segments=SourceEvidence.segments(original,clarification);
        var review=input.aiAllowed()?ai.review(segments):Optional.<AiReviewClient.Review>empty();
        var pairs=new LinkedHashSet<AiReviewClient.Pair>();
        // Pair exact positive/negative modal clauses in linear time; cap reported conflicts.
        var positives=new HashMap<String,Integer>();var negatives=new HashMap<String,Integer>();
        for(var s:segments){
            var match=CONFLICT.matcher(s.quote());
            if(!match.matches())continue;
            String key=(match.group(1)+" "+match.group(4)).toLowerCase(Locale.ROOT).replaceAll("\\s+"," ").strip();
            boolean negative=match.group(3)!=null;
            Integer other=(negative?positives:negatives).get(key);
            if(other!=null&&pairs.size()<80)pairs.add(new AiReviewClient.Pair(Math.min(other,s.id()),Math.max(other,s.id())));
            (negative?negatives:positives).putIfAbsent(key,s.id());
        }
        pairs.addAll(ExactConstraintConflicts.find(segments));
        review.ifPresent(r->pairs.addAll(r.conflicts()));
        var blocked=new HashSet<Integer>();
        var conflicts=new ArrayList<BriefDraft.Conflict>();
        var questions=new LinkedHashSet<String>();
        for(var pair:pairs){
            var a=segments.get(pair.first());var b=segments.get(pair.second());
            blocked.add(a.id());blocked.add(b.id());
            String question="Which requirement takes precedence: “"+a.quote()+"” or “"+b.quote()+"”?";
            conflicts.add(new BriefDraft.Conflict(question,a.evidence(a.quote()),b.evidence(b.quote())));
            questions.add(question);
        }
        var confirmed=new ArrayList<BriefDraft.EvidenceItem>();
        var unclear=new ArrayList<BriefDraft.EvidenceItem>();
        var deliverables=new LinkedHashMap<String,BriefDraft.EvidenceItem>();
        for(var s:segments){
            String q=s.quote();
            boolean ambiguous=VAGUE.matcher(q).find()||UNCERTAIN.matcher(q).find()||q.contains("?");
            var label=review.map(r->r.labels().get(s.id())).orElse(null);
            boolean clear=!ambiguous&&!blocked.contains(s.id())&&(DECISION_LINE.matcher(q).matches()||(label!=null?label.clear():EXPLICIT.matcher(q).find()));
            if(clear){
                confirmed.add(s.evidence(q));
                boolean output=!DECISION_LINE.matcher(q).matches()&&(label!=null?label.deliverable():OUTPUT.matcher(q).find()||DIRECT_OUTPUT.matcher(q).find());
                if(output&&!NEGATIVE.matcher(q).find())deliverables.putIfAbsent(q,s.evidence(q));
            } else {
                String reason=blocked.contains(s.id())?"Potential conflict — resolve before confirming."
                    :VAGUE.matcher(q).find()?"Specify the vague term with a measurable criterion."
                    :UNCERTAIN.matcher(q).find()?"Resolve the condition or alternative before confirming."
                    :"Confirm the intended requirement and acceptance criteria.";
                unclear.add(s.evidence(reason));
                if(!blocked.contains(s.id()))questions.add("What exactly should be agreed for: "+q);
            }
        }
        var missing=new ArrayList<String>();
        // Conservative review prompts; a keyword alone never proves a decision is resolved.
        String combined=original+"\n"+clarification;
        decision(combined,"Delivery date and milestones","What is the agreed delivery date and milestone schedule?",
            "(?i)\\b(?:deadline|delivery date|due date|due|deliver by)\\s*(?:is|:|=|on)?\\s*(?:\\d{1,2}[-/]\\d{1,2}|\\d{4}-\\d{2}-\\d{2}|\\d{1,2}\\s+(?:jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)\\w*|(?:jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)\\w*\\s+\\d{1,2})",missing,questions);
        decision(combined,"Budget and commercial limits","What is the approved budget?",
            "(?i)\\b(?:budget|approved cost)\\s*(?:is|:|=|of)?\\s*(?:₹|\\$|€|£|INR\\s*|USD\\s*)?\\d[\\d,.]*(?:\\s*(?:INR|USD|lakh|crore|rupees))?",missing,questions);
        decision(combined,"Acceptance criteria","What measurable conditions define acceptance?",
            "(?i)\\bacceptance criteria\\s*(?:is|are|:)\\s*[^\\n.!?]{8,}",missing,questions);
        decision(combined,"Final approver","Who approves the finished deliverables?",
            "(?i)\\b(?:approver|approved by|sign-off by)\\s*(?:is|:)?\\s*[a-z][a-z .'-]{2,}",missing,questions);
        // A human explicitly links an original ambiguity to a clear answer. Preserve both excerpts.
        var resolved=new ArrayList<BriefDraft.ResolvedAmbiguity>();
        var answers=new HashMap<Integer,BriefDraft.EvidenceItem>();
        for(var item:confirmed)if(item.source().equals("CLARIFICATION"))answers.put(item.start(),item);
        var conflictStarts=new HashSet<Integer>();
        for(var id:blocked){var segment=segments.get(id);if(segment.source().equals("REQUEST"))conflictStarts.add(segment.start());}
        if(input.resolutions()!=null)for(var link:input.resolutions()){
            if(link==null)continue;
            var answer=answers.get(link.clarificationStart());
            if(answer==null||conflictStarts.contains(link.requestStart()))continue;
            var candidate=unclear.stream().filter(i->i.source().equals("REQUEST")&&i.start()==link.requestStart()).findFirst();
            if(candidate.isPresent()){
                var item=candidate.get();
                unclear.remove(item);
                questions.remove("What exactly should be agreed for: "+item.quote());
                resolved.add(new BriefDraft.ResolvedAmbiguity(item,answer));
            }
        }
        int unresolved=unclear.size()+missing.size()+conflicts.size();
        var gate=new BriefDraft.DecisionGate(unresolved==0&&!confirmed.isEmpty()?"HUMAN_REVIEW":"NEEDS_CLARIFICATION",unresolved,
            "This is a draft, not authorization to start work. A person must verify all requirements, evidence and decisions.");
        String note=review.isPresent()?"AI classification with server-owned source evidence. Review all suggestions."
            :input.aiAllowed()?"AI unavailable or response invalid; conservative rule-based draft used."
            :"Local rule-based draft; no external AI request was sent.";
        return new BriefDraft(original,List.copyOf(confirmed),List.copyOf(unclear),List.copyOf(missing),
            List.copyOf(deliverables.keySet()),List.copyOf(questions),review.isPresent()?"AI_ASSISTED":"RULE_BASED_DRAFT",
            clarification,List.copyOf(conflicts),gate,note,List.copyOf(deliverables.values()),List.copyOf(resolved));
    }
    private static void decision(String source,String label,String question,String pattern,List<String> missing,Set<String> questions){
        // Even when a value is present, treat ambiguous or conditional decision excerpts as unresolved.
        boolean resolved=SourceEvidence.segments(source,"").stream().anyMatch(s->Pattern.compile(pattern).matcher(s.quote()).find()
            && !VAGUE.matcher(s.quote()).find()&&!UNCERTAIN.matcher(s.quote()).find()&&!s.quote().contains("?"));
        if(!resolved){missing.add(label);questions.add(question);}
    }
}
