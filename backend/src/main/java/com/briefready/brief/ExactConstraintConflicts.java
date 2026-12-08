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
    private record Interval(int id,String key,int low,int high){}
    private static Interval interval(SourceEvidence.Segment s){
        var r=RANGE.matcher(s.quote());
        if(r.matches()){
            int n=Integer.parseInt(r.group(3));
            String op=r.group(2).toLowerCase(Locale.ROOT);
            return new Interval(s.id(),key(r.group(1),r.group(4)),op.equals("at most")?0:n,op.equals("at least")?Integer.MAX_VALUE:n);
        }
        var c=COUNT.matcher(s.quote());
        if(!c.matches())return null;
        String v=c.group(2).toLowerCase(Locale.ROOT);
        int n=Integer.parseInt(WORDS.getOrDefault(v,v));
        return new Interval(s.id(),key(c.group(1),c.group(3)),n,n);
    }
    private static String key(String subject,String unit){
        return subject.toLowerCase(Locale.ROOT).replaceAll("\\s+"," ").strip().replaceFirst("^(?:the|our) ","")+":"+unit.toLowerCase(Locale.ROOT).replaceFirst("s$","");
    }
    private record Constraint(String key,String value){}
    private record Seen(int id,String value){}
    static List<AiReviewClient.Pair> find(List<SourceEvidence.Segment> segments){
        var groups=new LinkedHashMap<String,List<Seen>>();
        for(var segment:segments){
            var constraint=classify(segment.quote());
            if(constraint!=null)groups.computeIfAbsent(constraint.key(),k->new ArrayList<>()).add(new Seen(segment.id(),constraint.value()));
        }
        var pairs=new LinkedHashSet<AiReviewClient.Pair>();
        for(var group:groups.values()){
            if(group.size()<2)continue;
            var first=group.getFirst();
            var different=group.stream().filter(s->!s.value().equals(first.value())).findFirst();
            if(different.isEmpty())continue;
            // Each inconsistent statement is paired with a genuinely different value.
            for(var item:group){
                var other=item.value().equals(first.value())?different.get():first;
                pairs.add(new AiReviewClient.Pair(Math.min(item.id(),other.id()),Math.max(item.id(),other.id())));
            }
        }
        // One incompatible witness per excerpt keeps the response bounded.
        var intervals=segments.stream().map(ExactConstraintConflicts::interval).filter(Objects::nonNull).toList();
        for(var a:intervals)for(var b:intervals){
            if(a.key().equals(b.key())&&(a.high()<b.low()||b.high()<a.low())){
                pairs.add(new AiReviewClient.Pair(Math.min(a.id(),b.id()),Math.max(a.id(),b.id())));break;
            }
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
