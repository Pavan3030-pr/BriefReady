package com.briefready.brief;

import java.util.*;

/** Only retire an isolated, deterministic conflict when an exact client restatement is supplied.
 * More complex or overlapping contradictions stay unresolved. Never rewrite source excerpts.
 */
final class ConflictResolution {
    record Result(Set<Integer> retired,List<BriefDraft.ResolvedConflict> resolved,List<String> issues){}
    static Result apply(List<SourceEvidence.Segment> segments,Set<AiReviewClient.Pair> deterministic,
                        Set<AiReviewClient.Pair> all,List<BriefRequest.ConflictChoice> choices,
                        java.util.function.Predicate<SourceEvidence.Segment> eligible){
        var retired=new HashSet<Integer>();
        var records=new ArrayList<BriefDraft.ResolvedConflict>();
        var issues=new ArrayList<String>();
        if(choices==null)return new Result(Set.of(),List.of(),List.of());
        var used=new HashSet<Integer>();
        for(var choice:choices){
            var kept=lookup(segments,"REQUEST",choice.keptStart());
            var removed=lookup(segments,"REQUEST",choice.supersededStart());
            var answer=lookup(segments,"CLARIFICATION",choice.clarificationStart());
            if(kept==null||removed==null||answer==null||kept.id()==removed.id()||
               used.contains(kept.id())||used.contains(removed.id())||used.contains(answer.id())||
               !kept.quote().equals(answer.quote())||!eligible.test(kept)||!eligible.test(answer)||
               !deterministic.contains(pair(kept.id(),removed.id()))||
               all.stream().anyMatch(p->touches(p,kept.id(),removed.id(),answer.id())&&
                    !p.equals(pair(kept.id(),removed.id()))&&!p.equals(pair(answer.id(),removed.id())))){
                issues.add("A conflict choice could not be validated. Keep conflicting statements open and provide an exact client restatement of the selected requirement.");
                continue;
            }
            retired.add(removed.id());
            used.addAll(List.of(kept.id(),removed.id(),answer.id()));
            records.add(new BriefDraft.ResolvedConflict(kept.evidence(kept.quote()),removed.evidence(removed.quote()),answer.evidence(answer.quote())));
        }
        return new Result(Set.copyOf(retired),List.copyOf(records),List.copyOf(issues));
    }
    private static SourceEvidence.Segment lookup(List<SourceEvidence.Segment> segments,String source,int start){
        return segments.stream().filter(s->s.source().equals(source)&&s.start()==start).findFirst().orElse(null);
    }
    private static AiReviewClient.Pair pair(int a,int b){return new AiReviewClient.Pair(Math.min(a,b),Math.max(a,b));}
    private static boolean touches(AiReviewClient.Pair p,int a,int b,int c){
        return p.first()==a||p.second()==a||p.first()==b||p.second()==b||p.first()==c||p.second()==c;
    }
}
