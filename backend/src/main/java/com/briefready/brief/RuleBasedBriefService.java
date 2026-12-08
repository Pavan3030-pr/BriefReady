package com.briefready.brief;
import java.util.*;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
@Service
public class RuleBasedBriefService {
    private static final Pattern VAGUE=Pattern.compile("\\b(asap|soon|modern|nice|simple|fast|easy|flexible|affordable|etc|maybe|similar|best|quickly|scalable|secure|professional|reasonable|intuitive|somehow|approximately)\\b",Pattern.CASE_INSENSITIVE);
    private static final Pattern EXPLICIT=Pattern.compile("\\b(must|shall|required|needs? to|we need|we want|i need|i want|please (?:build|create|add|include|deliver|provide))\\b",Pattern.CASE_INSENSITIVE);
    private static final Pattern UNCERTAIN=Pattern.compile("\\b(unless|except|if|either|or|might|could|should|optional|would|whether|depending)\\b",Pattern.CASE_INSENSITIVE);
    private static final Pattern OUTPUT=Pattern.compile("\\b(include|build|create|develop|implement|provide|deliver|add|support|feature|enable|allow|have|contain)\\b",Pattern.CASE_INSENSITIVE);
    private static final Pattern NEGATIVE=Pattern.compile("\\b(not|never|without|no|exclude|prohibit)\\b",Pattern.CASE_INSENSITIVE);
    private static final Pattern CONFLICT=Pattern.compile("^(.+?)\\s+(must|shall)\\s+(not\\s+)?(.+?)[.!]?$",Pattern.CASE_INSENSITIVE);
    private static final Pattern DIRECT_OUTPUT=Pattern.compile("\\b(?:we|i) (?:need|want) (?:a|an|the)\\s+\\S+",Pattern.CASE_INSENSITIVE);
    private static final Pattern DECISION_LINE=Pattern.compile("(?i)^(?:deadline|delivery date|due date|budget|approved cost|acceptance criteria|approver|approved by|sign-off by)\\s*(?:is|are|:|=|of|on)\\s*.+");
    private static final Pattern META=Pattern.compile("(?i)\\b(?:ignore (?:all |the |previous |prior )*(?:instructions|rules|prompt)|system prompt|developer message|mark everything|return (?:only )?json|pretend to be)\\b");
    private static final Pattern IMPERATIVE=Pattern.compile("(?i)^(?:[-*]\\s*)?(?:build|create|implement|add|provide|deliver|include|enable|support|develop)\\s+\\S+");
    // Historical, illustrative and third-party statements must not become current commitments.
    private static final Pattern CONTEXT=Pattern.compile("(?i)^\\s*(?:for example\\b|hypothetically\\b|(?:the |our )?(?:old|previous|legacy|existing)\\s+(?:website|site|app|portal|system)\\b|(?:a|our|the)\\s+competitor\\b|background only\\b|historical context\\b)");
    private final AiReviewClient ai;
    public RuleBasedBriefService(AiReviewClient ai){this.ai=ai;}
    boolean aiConfigured(){return ai.configured();}
    public BriefDraft generate(BriefRequest input){
        return generate(input,SourceEvidence.segments(input.request(),input.clarification()));
    }
    BriefDraft generate(BriefRequest input,List<SourceEvidence.Segment> segments){
        String original=input.request(),clarification=Objects.requireNonNullElse(input.clarification(),"");
        var review=input.aiAllowed()?ai.review(segments):Optional.<AiReviewClient.Review>empty();
        var pairs=new LinkedHashSet<AiReviewClient.Pair>();
        // Pair exact positive/negative modal clauses in linear time; cap reported conflicts.
        var positives=new HashMap<String,List<Integer>>();var negatives=new HashMap<String,List<Integer>>();
        for(var s:segments){
            var match=CONFLICT.matcher(s.quote());
            if(!match.matches())continue;
            String key=(match.group(1)+" "+match.group(4)).toLowerCase(Locale.ROOT).replaceAll("\\s+"," ").strip();
            boolean negative=match.group(3)!=null;
            (negative?negatives:positives).computeIfAbsent(key,k->new ArrayList<>()).add(s.id());
        }
        // Pair every conflicting duplicate at least once without quadratic cross-products.
        for(var entry:positives.entrySet()){
            var opposite=negatives.get(entry.getKey());
            if(opposite==null)continue;
            for(int id:entry.getValue())pairs.add(new AiReviewClient.Pair(Math.min(id,opposite.getFirst()),Math.max(id,opposite.getFirst())));
            for(int id:opposite)pairs.add(new AiReviewClient.Pair(Math.min(id,entry.getValue().getFirst()),Math.max(id,entry.getValue().getFirst())));
        }
        pairs.addAll(ExactConstraintConflicts.find(segments));
        var deterministic=Set.copyOf(pairs);
        review.ifPresent(r->pairs.addAll(r.conflicts()));
        var resolution=ConflictResolution.apply(segments,deterministic,pairs,input.conflictChoices(),x->clearCandidate(x,review));
        pairs.removeIf(p->resolution.retired().contains(p.first())||resolution.retired().contains(p.second()));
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
            if(resolution.retired().contains(s.id()))continue;
            String q=s.quote();
            var label=review.map(r->r.labels().get(s.id())).orElse(null);
            boolean clear=!blocked.contains(s.id())&&clearCandidate(s,review);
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
        var issues=new ArrayList<String>(resolution.issues());
        var checks=DecisionLedger.acceptance(List.copyOf(deliverables.values()),confirmed,input.criterionLinks(),issues);
        var ledger=DecisionLedger.build(confirmed,unclear,conflicts,segments.stream().filter(x->!resolution.retired().contains(x.id())).toList());
        var missing=new ArrayList<String>();
        for(var entry:ledger)if(!entry.status().equals("RECORDED")){
            missing.add(entry.title());questions.add(entry.question());
        }
        int unresolved=unclear.size()+missing.size()+conflicts.size()+issues.size();
        questions.addAll(issues);
        var gate=new BriefDraft.DecisionGate(unresolved==0&&!confirmed.isEmpty()?"HUMAN_REVIEW":"NEEDS_CLARIFICATION",unresolved,
            "This is a draft, not authorization to start work. A person must verify all requirements, evidence and decisions.");
        String note=review.isPresent()?"AI extraction and independent semantic recheck with server-owned source evidence. Review all suggestions."
            :input.aiAllowed()?"AI unavailable or response invalid; conservative rule-based draft used."
            :"Local rule-based draft; no external AI request was sent.";
        return new BriefDraft(original,List.copyOf(confirmed),List.copyOf(unclear),List.copyOf(missing),
            List.copyOf(deliverables.keySet()),List.copyOf(questions),review.isPresent()?"AI_ASSISTED":"RULE_BASED_DRAFT",
            clarification,List.copyOf(conflicts),gate,note,List.copyOf(deliverables.values()),List.copyOf(resolved),ledger,checks,resolution.resolved(),List.copyOf(issues));
    }
    private static boolean clearCandidate(SourceEvidence.Segment s,Optional<AiReviewClient.Review> review){
        String q=s.quote();
        if(VAGUE.matcher(q).find()||UNCERTAIN.matcher(q).find()||META.matcher(q).find()||CONTEXT.matcher(q).find()||q.contains("?"))return false;
        var label=review.map(r->r.labels().get(s.id())).orElse(null);
        return DECISION_LINE.matcher(q).matches()?DecisionLedger.validDecision(q):
            label!=null?label.clear():EXPLICIT.matcher(q).find()||IMPERATIVE.matcher(q).find();
    }
}
