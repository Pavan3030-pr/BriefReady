package com.briefready.brief;

import java.util.*;

/** Resolve an explicitly selected conflict component atomically. All competing
 * original excerpts must be individually selected; AI-only edges never authorize retirement.
 */
final class ConflictResolution {
    record Result(Set<Integer> retired,List<BriefDraft.ResolvedConflict> resolved,List<String> issues){}
    private record Selection(SourceEvidence.Segment kept,SourceEvidence.Segment answer){}
    static Result apply(List<SourceEvidence.Segment> segments,Set<AiReviewClient.Pair> deterministic,
                        Set<AiReviewClient.Pair> all,List<BriefRequest.ConflictChoice> choices,
                        java.util.function.Predicate<SourceEvidence.Segment> eligible){
        if(choices==null||choices.isEmpty())return new Result(Set.of(),List.of(),List.of());
        var groups=new LinkedHashMap<Selection,LinkedHashSet<SourceEvidence.Segment>>();
        for(var choice:choices){
            var kept=lookup(segments,"REQUEST",choice.keptStart());
            var removed=lookup(segments,"REQUEST",choice.supersededStart());
            var answer=lookup(segments,"CLARIFICATION",choice.clarificationStart());
            if(kept==null||removed==null||answer==null||kept.id()==removed.id()||
               !kept.quote().equals(answer.quote())||!eligible.test(kept)||!eligible.test(answer)||
               !deterministic.contains(pair(kept.id(),removed.id()))||
               !groups.computeIfAbsent(new Selection(kept,answer),k->new LinkedHashSet<>()).add(removed))
                return invalid();
        }
        var retired=new HashSet<Integer>();
        var used=new HashSet<Integer>();
        var records=new ArrayList<BriefDraft.ResolvedConflict>();
        for(var entry:groups.entrySet()){
            var kept=entry.getKey().kept();var answer=entry.getKey().answer();
            var removed=entry.getValue();
            var ids=new HashSet<Integer>();ids.add(kept.id());ids.add(answer.id());
            for(var r:removed)ids.add(r.id());
            if(!Collections.disjoint(used,ids))return invalid();
            // No external edge or AI-only edge may be hidden by this selection.
            for(var p:all){
                boolean a=ids.contains(p.first()),b=ids.contains(p.second());
                if(a!=b||(a&&b&&(!deterministic.contains(p)||p.equals(pair(kept.id(),answer.id())))))
                    return invalid();
            }
            for(var r:removed){
                retired.add(r.id());
                records.add(new BriefDraft.ResolvedConflict(kept.evidence(kept.quote()),r.evidence(r.quote()),answer.evidence(answer.quote())));
            }
            used.addAll(ids);
        }
        return new Result(Set.copyOf(retired),List.copyOf(records),List.of());
    }
    private static Result invalid(){
        return new Result(Set.of(),List.of(),List.of("A conflict choice could not be validated. Select every competing original statement in the conflict group and provide an exact client restatement. No conflicting statement was retired."));
    }
    private static SourceEvidence.Segment lookup(List<SourceEvidence.Segment> segments,String source,int start){
        return segments.stream().filter(s->s.source().equals(source)&&s.start()==start).findFirst().orElse(null);
    }
    private static AiReviewClient.Pair pair(int a,int b){return new AiReviewClient.Pair(Math.min(a,b),Math.max(a,b));}
}
