package com.briefready.brief;
import java.util.*;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
@Service
public class RuleBasedBriefService {
    private static final Pattern EXPLICIT=Pattern.compile("\\b(must|shall|required|needs? to|we need|we want|i need|i want|please (?:build|create|add|include|deliver|provide))\\b",Pattern.CASE_INSENSITIVE);
    private static final Pattern OUTPUT=Pattern.compile("\\b(include|build|create|develop|implement|provide|deliver|add|support|feature|enable|allow|have|contain|display|send|notify|show|generate|export)\\b",Pattern.CASE_INSENSITIVE);
    private static final Pattern NEGATIVE=Pattern.compile("\\b(not|never|without|no|exclude|prohibit)\\b",Pattern.CASE_INSENSITIVE);
    private static final Pattern CONFLICT=Pattern.compile("^(.+?)\\s+(must|shall)\\s+(not\\s+)?(.+?)[.!]?$",Pattern.CASE_INSENSITIVE);
    private static final Pattern DIRECT_OUTPUT=Pattern.compile("\\b(?:we|i) (?:need|want) (?:a|an|the)\\s+\\S+",Pattern.CASE_INSENSITIVE);
    private static final Pattern DECISION_LINE=Pattern.compile("(?i)^(?:deadline|delivery date|due date|budget|approved cost|acceptance criteria|approver|approved by|sign-off by)\\s*(?:is|are|:|=|of|on)\\s*.+");
    private static final Pattern IMPERATIVE=Pattern.compile("(?i)^(?:[-*]\\s*)?(?:build|create|implement|add|provide|deliver|include|enable|support|develop)\\s+\\S+");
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
        // Complete internal contradiction graph, including conflicting duplicates.
        for(var entry:positives.entrySet()){
            var opposite=negatives.get(entry.getKey());
            if(opposite==null)continue;
            for(int a:entry.getValue())for(int b:opposite)
                pairs.add(new AiReviewClient.Pair(Math.min(a,b),Math.max(a,b)));
        }
        pairs.addAll(ExactConstraintConflicts.find(segments));
        pairs.addAll(ScopeRelationships.find(segments));
        var deterministic=Set.copyOf(pairs);
        review.ifPresent(r->pairs.addAll(r.conflicts()));
        var resolution=ConflictResolution.apply(segments,deterministic,pairs,input.conflictChoices(),x->clearCandidate(x,review));
        pairs.removeIf(p->resolution.retired().contains(p.first())||resolution.retired().contains(p.second()));
        // Publish a bounded witness per affected excerpt, preferring request-request
        // edges so clients can select original statements. Keep the complete graph above.
        var witnesses=new LinkedHashSet<AiReviewClient.Pair>();
        var covered=new HashSet<Integer>();
        var ordered=pairs.stream().sorted(Comparator.comparingInt((AiReviewClient.Pair p)->
            segments.get(p.first()).source().equals("REQUEST")&&segments.get(p.second()).source().equals("REQUEST")?0:1)
            .thenComparingInt(AiReviewClient.Pair::first).thenComparingInt(AiReviewClient.Pair::second)).toList();
        for(var p:ordered)if(!covered.contains(p.first())||!covered.contains(p.second())){
            witnesses.add(p);covered.add(p.first());covered.add(p.second());
        }
        var blocked=new HashSet<Integer>();
        var conflicts=new ArrayList<BriefDraft.Conflict>();
        for(var pair:witnesses){
            var a=segments.get(pair.first());var b=segments.get(pair.second());
            blocked.add(a.id());blocked.add(b.id());
            String question=ScopeRelationships.question(a,b);
            conflicts.add(new BriefDraft.Conflict(question,a.evidence(a.quote()),b.evidence(b.quote())));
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
                boolean output=!ScopeRelationships.dependency(q)&&!RequirementClarity.responsibility(q)&&!DECISION_LINE.matcher(q).matches()&&(s.kind()==SourceEvidence.Kind.QUANTIFIED_OUTPUT||(label!=null?label.deliverable():OUTPUT.matcher(q).find()||DIRECT_OUTPUT.matcher(q).find()));
                if(output&&!NEGATIVE.matcher(q).find())deliverables.putIfAbsent(q,s.evidence(q));
            } else {
                String reason=blocked.contains(s.id())?"Potential conflict — resolve before confirming."
                    :RequirementClarity.deferred(q)?"Replace deferred or implicit scope with an explicit, measurable client decision."
                    :RequirementClarity.vague(q)?"Specify the vague term with a measurable criterion."
                    :RequirementClarity.uncertain(q)?"Resolve the condition or alternative before confirming."
                    :"Confirm the intended requirement and acceptance criteria.";
                unclear.add(s.evidence(reason));
            }
        }
        // A link is a proposed resolution. Require clear source evidence and supported relevance.
        var issues=new ArrayList<String>(resolution.issues());
        var resolved=new ArrayList<BriefDraft.ResolvedAmbiguity>();
        var answers=new HashMap<Integer,BriefDraft.EvidenceItem>();
        for(var item:confirmed)if(item.source().equals("CLARIFICATION"))answers.put(item.start(),item);
        var conflictStarts=new HashSet<Integer>();
        for(var id:blocked){var segment=segments.get(id);if(segment.source().equals("REQUEST"))conflictStarts.add(segment.start());}
        var usedLinks=new HashSet<Integer>();
        if(input.resolutions()!=null)for(var link:input.resolutions()){
            if(link==null)continue;
            var answer=answers.get(link.clarificationStart());
            var candidate=unclear.stream().filter(i->i.source().equals("REQUEST")&&i.start()==link.requestStart()).findFirst();
            if(answer==null||conflictStarts.contains(link.requestStart())||candidate.isEmpty()||!usedLinks.add(link.requestStart())){
                issues.add("Clarification link was not validated: choose one current unresolved, non-conflicting excerpt and a confirmed client answer.");
                continue;
            }
            var item=candidate.get();
            var context=segments.stream().filter(s->s.source().equals(item.source())&&s.start()==item.start()).findFirst().map(SourceEvidence.Segment::context).orElse(item.quote());
            var missing=ClarificationRelevance.missing(item.quote(),answer.quote(),context);
            if(!missing.isEmpty()){
                issues.add("Clarification remains open for “"+item.quote()+"”: the selected answer does not establish "+String.join(", ",missing)+".");
                continue;
            }
            unclear.remove(item);
            resolved.add(new BriefDraft.ResolvedAmbiguity(item,answer));
        }
        var checks=DecisionLedger.acceptance(List.copyOf(deliverables.values()),confirmed,input.criterionLinks(),issues);
        var ledger=DecisionLedger.build(confirmed,unclear,conflicts,segments.stream().filter(x->!resolution.retired().contains(x.id())).toList());
        var missing=new ArrayList<String>();
        for(var entry:ledger)if(!entry.status().equals("RECORDED")){
            missing.add(entry.title());
        }
        int unresolved=unclear.size()+missing.size()+conflicts.size()+issues.size();
        var questions=ClientQuestions.build(conflicts,unclear,ledger,issues);
        var gate=new BriefDraft.DecisionGate(unresolved==0&&!confirmed.isEmpty()?"HUMAN_REVIEW":"NEEDS_CLARIFICATION",unresolved,
            "This is a draft, not authorization to start work. A person must verify all requirements, evidence and decisions.");
        String note=review.isPresent()?"AI extraction and independent semantic recheck with server-owned source evidence. Review all suggestions."
            :input.aiAllowed()?"AI unavailable or response invalid; conservative rule-based draft used."
            :"Local rule-based draft; no external AI request was sent.";
        return EvidenceLock.validate(new BriefDraft(original,List.copyOf(confirmed),List.copyOf(unclear),List.copyOf(missing),
            List.copyOf(deliverables.keySet()),List.copyOf(questions),review.isPresent()?"AI_ASSISTED":"RULE_BASED_DRAFT",
            clarification,List.copyOf(conflicts),gate,note,List.copyOf(deliverables.values()),List.copyOf(resolved),ledger,checks,resolution.resolved(),List.copyOf(issues)),segments);
    }
    private static boolean clearCandidate(SourceEvidence.Segment s,Optional<AiReviewClient.Review> review){
        String q=s.quote();
        if(s.kind()==SourceEvidence.Kind.VAGUE_QUALIFIER||RequirementClarity.blocked(q))return false;
        if(s.kind()==SourceEvidence.Kind.QUANTIFIED_OUTPUT||RequirementClarity.responsibility(q)||ScopeRelationships.dependency(q))return true;
        var label=review.map(r->r.labels().get(s.id())).orElse(null);
        return DECISION_LINE.matcher(q).matches()?DecisionLedger.validDecision(q):
            label!=null?label.clear():EXPLICIT.matcher(q).find()||IMPERATIVE.matcher(q).find();
    }
}
