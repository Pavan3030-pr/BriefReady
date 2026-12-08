package com.briefready.brief;

import java.util.*;
import java.math.BigDecimal;
import java.util.regex.Pattern;

/** Narrow, deterministic comparisons of explicitly exact constraints. */
final class ExactConstraintConflicts {
    private static final Map<String,String> WORDS=Map.of("one","1","two","2","three","3","four","4","five","5","six","6","seven","7","eight","8","nine","9","ten","10");
    private static final Pattern COUNT=Pattern.compile("(?i)^(.+?)\\s+(?:must|shall)\\s+(?:have|include|contain|consist of)\\s+(?:exactly\\s+)?(\\d{1,6}|one|two|three|four|five|six|seven|eight|nine|ten)\\s+(pages?|screens?|modules?|reports?|sections?)[.!]?$");
    private static final Pattern DATE=Pattern.compile("(?i)^(?:deadline|due date|delivery date)\\s*(?:is|:|=)\\s*(\\d{4}-\\d{2}-\\d{2})[.!]?$");
    private static final Pattern OWNER=Pattern.compile("(?i)^(?:final approver|approver|sign-off by)\\s*(?:is|:|=)\\s*([a-z][a-z .'-]{2,80})[.!]?$");
    private static final Pattern MONEY=Pattern.compile("(?i)^(?:budget|approved cost)\\s*(?:is|:|=|of)\\s*(?:(₹|\\$|€|£|INR|USD|EUR|GBP)\\s*([0-9]{1,12}(?:,[0-9]{3})*(?:\\.[0-9]{1,2})?)|([0-9]{1,12}(?:,[0-9]{3})*(?:\\.[0-9]{1,2})?)\\s*(INR|USD|EUR|GBP|rupees))[.!]?$");
    private static final Pattern RANGE=Pattern.compile("(?i)^(.+?)\\s+(?:must|shall)\\s+(?:have|include|contain|consist of)\\s+(at least|at most|exactly)\\s+(\\d{1,6})\\s+(pages?|screens?|modules?|reports?|sections?)[.!]?$");
    private static final Pattern DURATION=Pattern.compile("(?i)^(.+?)\\s+(?:must|shall)\\s+(respond|load|complete)\\s+(?:in\\s+)?(within|at most|at least|exactly)\\s+(\\d{1,8}(?:\\.\\d{1,3})?)\\s*(ms|milliseconds?|seconds?|minutes?)[.!]?$");
    private record Interval(int id,String key,BigDecimal low,BigDecimal high){}
    private static Interval bounds(int id,String key,String op,BigDecimal n){
        return new Interval(id,key,op.equals("at most")||op.equals("within")?BigDecimal.ZERO:n,op.equals("at least")?null:n);
    }
    private static boolean disjoint(Interval a,Interval b){
        return (a.high()!=null&&a.high().compareTo(b.low())<0)||(b.high()!=null&&b.high().compareTo(a.low())<0);
    }
    private static Interval interval(SourceEvidence.Segment s){
        if(RequirementClarity.blocked(s.quote()))return null;
        // Recognize a quantified website subspan only when the trusted
        // segmentation grammar established it, not arbitrary quoted fragments.
        if(s.kind()==SourceEvidence.Kind.QUANTIFIED_OUTPUT){
            String number=s.quote().toLowerCase(Locale.ROOT).split("-",2)[0];
            return bounds(s.id(),key("website","pages"),"exactly",new BigDecimal(WORDS.getOrDefault(number,number)));
        }
        var website=Pattern.compile("(?i)^(?:build|create|develop)\\s+(?:a|an|the)\\s+(\\d{1,6}|one|two|three|four|five|six|seven|eight|nine|ten)-page\\s+website[.!]?$").matcher(s.quote());
        if(website.matches()){
            String number=website.group(1).toLowerCase(Locale.ROOT);
            return bounds(s.id(),key("website","pages"),"exactly",new BigDecimal(WORDS.getOrDefault(number,number)));
        }
        var duration=DURATION.matcher(s.quote());
        if(duration.matches()){
            String unit=duration.group(5).toLowerCase(Locale.ROOT);
            var factor=unit.startsWith("min")?BigDecimal.valueOf(60000):unit.startsWith("sec")?BigDecimal.valueOf(1000):BigDecimal.ONE;
            return bounds(s.id(),key(duration.group(1),"duration-"+duration.group(2).toLowerCase(Locale.ROOT)),duration.group(3).toLowerCase(Locale.ROOT),new BigDecimal(duration.group(4)).multiply(factor));
        }
        var r=RANGE.matcher(s.quote());
        if(r.matches()){
            int n=Integer.parseInt(r.group(3));
            String op=r.group(2).toLowerCase(Locale.ROOT);
            return bounds(s.id(),key(r.group(1),r.group(4)),op,BigDecimal.valueOf(n));
        }
        var c=COUNT.matcher(s.quote());
        if(!c.matches())return null;
        String v=c.group(2).toLowerCase(Locale.ROOT);
        int n=Integer.parseInt(WORDS.getOrDefault(v,v));
        return bounds(s.id(),key(c.group(1),c.group(3)),"exactly",BigDecimal.valueOf(n));
    }
    private static String key(String subject,String unit){
        String normalized=subject.toLowerCase(Locale.ROOT).replaceAll("\\s+"," ").strip().replaceFirst("^(?:the|our) ","");
        if(normalized.equals("site"))normalized="website";
        return normalized+":"+unit.toLowerCase(Locale.ROOT).replaceFirst("s$","");
    }
    private record Constraint(String key,String value){}
    private record Seen(int id,String value){}
    static List<AiReviewClient.Pair> find(List<SourceEvidence.Segment> segments){
        var groups=new LinkedHashMap<String,List<Seen>>();
        for(var segment:segments){
            if(RequirementClarity.blocked(segment.quote()))continue;
            var constraint=classify(segment.quote());
            if(constraint!=null)groups.computeIfAbsent(constraint.key(),k->new ArrayList<>()).add(new Seen(segment.id(),constraint.value()));
        }
        var pairs=new LinkedHashSet<AiReviewClient.Pair>();
        // Complete internal graph; the service emits bounded witnesses only after resolution.
        for(var group:groups.values())for(int i=0;i<group.size();i++)for(int j=i+1;j<group.size();j++){
            var a=group.get(i);var b=group.get(j);
            if(!a.value().equals(b.value()))pairs.add(new AiReviewClient.Pair(a.id(),b.id()));
        }
        var intervals=segments.stream().map(ExactConstraintConflicts::interval).filter(Objects::nonNull).toList();
        for(int i=0;i<intervals.size();i++)for(int j=i+1;j<intervals.size();j++){
            var a=intervals.get(i);var b=intervals.get(j);
            if(a.key().equals(b.key())&&disjoint(a,b))pairs.add(new AiReviewClient.Pair(a.id(),b.id()));
        }
        return List.copyOf(pairs);
    }
    private static Constraint classify(String text){
        var count=COUNT.matcher(text);
        if(count.matches()){
            String value=count.group(2).toLowerCase(Locale.ROOT);
            value=WORDS.getOrDefault(value,value);
            String unit=count.group(3).toLowerCase(Locale.ROOT).replaceFirst("s$","");
            return new Constraint("count:"+count.group(1).toLowerCase(Locale.ROOT).replaceAll("\\s+"," ").strip()+":"+unit,String.valueOf(Integer.parseInt(value)));
        }
        var date=DATE.matcher(text);
        if(date.matches()){
            try{return new Constraint("deadline",java.time.LocalDate.parse(date.group(1)).toString());}
            catch(java.time.DateTimeException invalid){return null;}
        }
        var money=MONEY.matcher(text);
        if(money.matches()){
            String currency=Objects.requireNonNullElse(money.group(1),money.group(4)).toUpperCase(Locale.ROOT);
            currency=switch(currency){case "₹","RUPEES"->"INR";case "$"->"USD";case "€"->"EUR";case "£"->"GBP";default->currency;};
            String amount=Objects.requireNonNullElse(money.group(2),money.group(3)).replace(",","");
            return new Constraint("budget:"+currency,new BigDecimal(amount).stripTrailingZeros().toPlainString());
        }
        var owner=OWNER.matcher(text);
        if(owner.matches())return new Constraint("approver",owner.group(1).strip().toLowerCase(Locale.ROOT));
        return null;
    }
}
