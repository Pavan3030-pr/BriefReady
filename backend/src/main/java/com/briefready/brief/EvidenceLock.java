package com.briefready.brief;

import java.util.*;

/** Final fail-closed evidence boundary. Exact source identity is necessary,
 * not sufficient to prove arbitrary semantic claims. The engine owns all
 * evidence; the model can only propose labels for known segments. */
final class EvidenceLock {
    private record Span(String source,int start,int end){}
    private static Span span(BriefDraft.EvidenceItem item){return new Span(item.source(),item.start(),item.end());}
    static final class InvalidEvidence extends RuntimeException {}
    private static void require(boolean condition){if(!condition)throw new InvalidEvidence();}
    private static boolean matches(String source,int start,int end,String quote){
        return source!=null&&quote!=null&&start>=0&&end>start&&end<=source.length()
            &&source.substring(start,end).equals(quote)
            &&!(start>0&&Character.isLowSurrogate(source.charAt(start))&&Character.isHighSurrogate(source.charAt(start-1)))
            &&!(end<source.length()&&Character.isHighSurrogate(source.charAt(end-1))&&Character.isLowSurrogate(source.charAt(end)));
    }
    private static void verify(BriefDraft.EvidenceItem item,Map<Span,String> trusted){
        require(item!=null&&item.quote()!=null&&item.quote().equals(trusted.get(span(item))));
    }
    static BriefDraft validate(BriefDraft d,List<SourceEvidence.Segment> segments){
        var trusted=new HashMap<Span,String>();
        for(var s:segments){
            String source=s.source().equals("REQUEST")?d.originalRequest():s.source().equals("CLARIFICATION")?d.clarification():null;
            require(matches(source,s.start(),s.end(),s.quote()));
            require(trusted.put(new Span(s.source(),s.start(),s.end()),s.quote())==null);
        }
        var confirmed=new HashSet<Span>();
        for(var item:d.confirmedRequirements()){
            verify(item,trusted);
            require(item.quote().equals(item.text())&&confirmed.add(span(item)));
        }
        for(var item:d.ambiguities()){verify(item,trusted);require(!confirmed.contains(span(item)));}
        for(var conflict:d.conflicts()){
            verify(conflict.first(),trusted);verify(conflict.second(),trusted);
            require(!span(conflict.first()).equals(span(conflict.second())));
            require(!confirmed.contains(span(conflict.first()))&&!confirmed.contains(span(conflict.second())));
        }
        require(d.deliverables().size()==d.deliverableEvidence().size()&&d.deliverables().size()==d.acceptanceChecks().size());
        for(int i=0;i<d.deliverables().size();i++){
            var item=d.deliverableEvidence().get(i);verify(item,trusted);
            require(confirmed.contains(span(item))&&item.quote().equals(item.text())&&item.quote().equals(d.deliverables().get(i)));
            var check=d.acceptanceChecks().get(i);
            verify(check.deliverable(),trusted);require(item.equals(check.deliverable()));
            if(check.linkedCriterion()!=null){verify(check.linkedCriterion(),trusted);require(confirmed.contains(span(check.linkedCriterion())));}
        }
        for(var entry:d.decisionLedger())for(var item:entry.evidence())verify(item,trusted);
        for(var resolved:d.resolvedAmbiguities()){verify(resolved.original(),trusted);verify(resolved.answer(),trusted);}
        for(var resolved:d.resolvedConflicts()){
            verify(resolved.kept(),trusted);verify(resolved.superseded(),trusted);verify(resolved.answer(),trusted);
            require(!confirmed.contains(span(resolved.superseded())));
        }
        return d;
    }
}
