package com.briefready.brief;

import java.util.*;
import java.util.regex.Pattern;

/** Explicit mutually exclusive roles and ordering constraints. Ordinary shared
 * responsibilities are compatible. Never infer exclusivity from "will provide".
 * Only a narrow same-resource grammar creates deterministic contradiction edges. */
final class ScopeRelationships {
    private static final String ACTOR="we|(?:the\\s+)?(?:client|customer|developer|development team|agency)";
    private static final String RESOURCE="content|copy|images|assets|product data|source data|test data|brand guidelines|credentials|hosting account|domain name";
    private static final Pattern DUTY=Pattern.compile("(?i)^("+ACTOR+")\\s+(?:will|must|shall)\\s+(?:(not|never|exclusively|solely)\\s+)?(provide|supply|own)\\s+(?:the\\s+)?("+RESOURCE+")[.!]?$");
    private static final Pattern SOLE=Pattern.compile("(?i)^("+ACTOR+")\\s+(?:will|must|shall)\\s+be\\s+the\\s+(?:sole|only)\\s+(provider|owner)\\s+of\\s+(?:the\\s+)?("+RESOURCE+")[.!]?$");
    private static final String MILESTONE="design approval|content approval|content delivery|development|testing|deployment|launch|handoff|payment approval";
    private static final Pattern ORDER=Pattern.compile("(?i)^(?:the\\s+)?("+MILESTONE+")\\s+must\\s+(?:occur|happen|finish|be completed)\\s+(before|after)\\s+(?:the\\s+)?("+MILESTONE+")[.!]?$");
    private record Duty(int id,String actor,String action,String resource,boolean positive,boolean exclusive){}
    private record Order(int id,String before,String after){}
    private static String actor(String value){
        String a=value.toLowerCase(Locale.ROOT).replaceAll("\\s+"," ").replaceFirst("^the ","");
        return switch(a){case "we","customer"->"client";case "development team"->"developer";default->a;};
    }
    private static String norm(String value){return value.toLowerCase(Locale.ROOT).replaceAll("\\s+"," ");}
    private static Duty duty(SourceEvidence.Segment s){
        if(RequirementClarity.blocked(s.quote()))return null;
        var m=DUTY.matcher(s.quote());
        if(m.matches()){
            String modifier=Objects.requireNonNullElse(m.group(2),"").toLowerCase(Locale.ROOT);
            return new Duty(s.id(),actor(m.group(1)),m.group(3).equalsIgnoreCase("own")?"own":"provide",norm(m.group(4)),
                !Set.of("not","never").contains(modifier),Set.of("solely","exclusively").contains(modifier));
        }
        var sole=SOLE.matcher(s.quote());
        if(sole.matches())return new Duty(s.id(),actor(sole.group(1)),sole.group(2).equalsIgnoreCase("owner")?"own":"provide",norm(sole.group(3)),true,true);
        return null;
    }
    static boolean responsibility(String quote){
        return duty(new SourceEvidence.Segment(0,quote,"REQUEST",0,quote.length()))!=null;
    }
    private static Order order(SourceEvidence.Segment s){
        if(RequirementClarity.blocked(s.quote()))return null;
        var m=ORDER.matcher(s.quote());if(!m.matches())return null;
        String a=norm(m.group(1)),b=norm(m.group(3));
        return m.group(2).equalsIgnoreCase("before")?new Order(s.id(),a,b):new Order(s.id(),b,a);
    }
    static boolean dependency(String quote){return order(new SourceEvidence.Segment(0,quote,"REQUEST",0,quote.length()))!=null;}
    private static AiReviewClient.Pair pair(int a,int b){return new AiReviewClient.Pair(Math.min(a,b),Math.max(a,b));}
    static List<AiReviewClient.Pair> find(List<SourceEvidence.Segment> segments){
        var pairs=new LinkedHashSet<AiReviewClient.Pair>();
        var duties=segments.stream().map(ScopeRelationships::duty).filter(Objects::nonNull).toList();
        for(int i=0;i<duties.size();i++)for(int j=i+1;j<duties.size();j++){
            var a=duties.get(i);var b=duties.get(j);
            if(!a.action().equals(b.action())||!a.resource().equals(b.resource()))continue;
            boolean same=a.actor().equals(b.actor());
            if((same&&a.positive()!=b.positive())||(!same&&a.positive()&&b.positive()&&(a.exclusive()||b.exclusive())))
                pairs.add(pair(a.id(),b.id()));
        }
        var orders=segments.stream().map(ScopeRelationships::order).filter(Objects::nonNull).toList();
        // Direct inverse orderings have a two-source deterministic proof.
        // Longer dependency cycles are not represented as false pairwise conflicts.
        for(int i=0;i<orders.size();i++)for(int j=i+1;j<orders.size();j++){
            var a=orders.get(i);var b=orders.get(j);
            if(!a.before().equals(a.after())&&a.before().equals(b.after())&&a.after().equals(b.before()))pairs.add(pair(a.id(),b.id()));
        }
        return List.copyOf(pairs);
    }
    static String question(SourceEvidence.Segment a,SourceEvidence.Segment b){
        var first=duty(a);var second=duty(b);
        if(first!=null&&second!=null&&first.action().equals(second.action())&&first.resource().equals(second.resource()))
            return "Which party is responsible for "+first.resource()+", and is that responsibility exclusive? Resolve “"+a.quote()+"” versus “"+b.quote()+"”.";
        var firstOrder=order(a);var secondOrder=order(b);
        if(firstOrder!=null&&secondOrder!=null)
            return "Which milestone must happen first? Confirm the dependency order in “"+a.quote()+"” versus “"+b.quote()+"”.";
        return "Which requirement takes precedence: “"+a.quote()+"” or “"+b.quote()+"”?";
    }
}
