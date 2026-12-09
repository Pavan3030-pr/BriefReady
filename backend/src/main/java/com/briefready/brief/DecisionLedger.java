package com.briefready.brief;
import java.time.LocalDate;
import java.util.*;
import java.util.regex.Pattern;

final class DecisionLedger {
    private record Definition(String key,String title,String priority,String impact,String question,Pattern topic,Pattern value){}
    private static final List<Definition> DEFINITIONS=List.of(
        new Definition("schedule","Delivery date and milestones","CRITICAL","Delivery planning and commitments depend on an agreed date.","What is the agreed delivery date and milestone schedule?",
            Pattern.compile("(?i)\\b(?:deadline|delivery date|due date|deliver by)\\b"),
            Pattern.compile("(?i)\\b(?:deadline|delivery date|due date|deliver by)\\s*(?:is|:|=|on)?\\s*(\\d{4}-\\d{2}-\\d{2}|\\d{1,2}\\s+(?:jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)\\w*\\s+\\d{4})\\b")),
        new Definition("budget","Budget and commercial limits","CRITICAL","Commercial scope and feasibility cannot be agreed without a budget.","What is the approved budget and currency?",
            Pattern.compile("(?i)\\b(?:budget|approved cost)\\b"),
            Pattern.compile("(?i)\\b(?:budget|approved cost)\\s*(?:is|:|=|of)?\\s*(?:(?:₹|\\$|€|£|INR\\s*|USD\\s*|EUR\\s*|GBP\\s*)\\d[\\d,.]*|\\d[\\d,.]*\\s*(?:INR|USD|EUR|GBP|rupees))\\b")),
        new Definition("acceptance","Acceptance criteria","HIGH","Without an agreed acceptance condition, delivery cannot be objectively reviewed.","What measurable conditions define acceptance?",
            Pattern.compile("(?i)\\bacceptance criteria\\b"),
            Pattern.compile("(?i)\\bacceptance criteria\\s*(?:is|are|:)\\s*[^\\n.!?]{8,}")),
        new Definition("approver","Final approver","HIGH","The person responsible for sign-off must be known.","Who approves the finished deliverables?",
            Pattern.compile("(?i)\\b(?:approver|approved by|sign-off by)\\b"),
            Pattern.compile("(?i)\\b(?:approver|approved by|sign-off by)\\s*(?:is|:)?\\s*[a-z][a-z .'-]{2,}"))
    );
    private static final Pattern NON_COMMITMENT=Pattern.compile("(?i)\\b(?:not|never|none|unknown|tbd|pending|undecided|unconfirmed|maybe|tentative|proposed|estimate|to be decided|to be confirmed|not sure|nobody)\\b|\\?");
    private static final Pattern DEPENDENCY=Pattern.compile("(?i)\\b(?:depends on|dependent on|blocked by|prerequisite|requires .{1,100} before|cannot .{1,100} until)\\b");
    private static final Pattern VALID_BUDGET=Pattern.compile("(?i)^(?:budget|approved cost)\\s*(?:is|:|=|of)?\\s*(?:(?:₹|\\$|€|£|INR|USD|EUR|GBP)\\s*(?:\\d{1,12}|\\d{1,3}(?:,\\d{3}){1,3})(?:\\.\\d{1,2})?|(?:\\d{1,12}|\\d{1,3}(?:,\\d{3}){1,3})(?:\\.\\d{1,2})?\\s*(?:INR|USD|EUR|GBP|rupees))[.!]?$");
    private static final Pattern UNASSIGNED=Pattern.compile("(?i)\\b(?:someone|anyone|anybody|everyone|whoever|unnamed|unassigned|a person|the team)\\b");
    private static final Pattern SUBJECTIVE_CRITERION=Pattern.compile("(?i)\\b(?:looks good|good enough|as expected|client is happy|works well|everything is fine|nice to use|acceptable quality)\\b");
    private static String proposedCheck(String source){
        String q=source.toLowerCase(Locale.ROOT);
        if(q.matches("(?s).*\\b(?:login|authentication|sign-in)\\b.*"))
            return "Proposed test: exercise valid and invalid credentials; verify valid access and rejection of invalid access. Confirm roles and expected outcomes with the client.";
        if(q.contains("contact form")||q.contains("registration form"))
            return "Proposed test: submit one valid form and one invalid form; verify the agreed success response and validation behavior.";
        if(q.matches("(?s).*\\b(?:export|download|reports?|reporting)\\b.*"))
            return "Proposed test: compare one representative output against its source data and verify the agreed format, fields and totals.";
        if(q.matches("(?s).*\\b(?:search|filter|filters)\\b.*"))
            return "Proposed test: run an agreed matching query and a no-result query; compare returned records against the expected result set.";
        if(q.matches("(?s).*\\b(?:payment|payments|checkout)\\b.*"))
            return "Proposed test: use test-mode successful and declined transactions; verify agreed order status and prevent duplicate processing.";
        if(q.matches("(?s).*\\b(?:notification|notifications|email)\\b.*"))
            return "Proposed test: trigger the agreed event once and verify delivery to the intended recipient without duplicate messages.";
        if(q.matches("(?s).*\\b(?:dashboard|analytics)\\b.*"))
            return "Proposed test: use a fixed sample dataset and compare each agreed displayed metric with independently calculated values.";
        return "Proposed test: demonstrate the exact requested output against a client-approved example and record the expected and observed result.";
    }
    static List<BriefDraft.DecisionItem> build(List<BriefDraft.EvidenceItem> confirmed,List<BriefDraft.EvidenceItem> unclear,List<BriefDraft.Conflict> conflicts,List<SourceEvidence.Segment> segments){
        var items=new ArrayList<BriefDraft.DecisionItem>();
        for(var d:DEFINITIONS){
            var conflict=conflicts.stream().filter(c->d.topic().matcher(c.first().quote()).find()&&d.topic().matcher(c.second().quote()).find()).findFirst();
            var known=confirmed.stream().filter(i->matches(d,i.quote())).toList();
            var uncertain=unclear.stream().filter(i->d.topic().matcher(i.quote()).find()).toList();
            if(conflict.isPresent()){
                var c=conflict.get();
                items.add(new BriefDraft.DecisionItem(d.key(),d.title(),"CONFLICT",d.priority(),d.impact()+" Conflicting source statements require an explicit client choice.",d.question(),List.of(c.first(),c.second())));
            }else if(!known.isEmpty()&&uncertain.isEmpty()){
                items.add(new BriefDraft.DecisionItem(d.key(),d.title(),"RECORDED",d.priority(),d.impact(),d.question(),known));
            }else{
                var evidence=new ArrayList<BriefDraft.EvidenceItem>(known);evidence.addAll(uncertain);
                items.add(new BriefDraft.DecisionItem(d.key(),d.title(),"OPEN",d.priority(),d.impact()+(evidence.isEmpty()?" No confirmed source value is available.":" Source evidence is incomplete or uncertain; confirm the value with the client."),d.question(),List.copyOf(evidence)));
            }
        }
        for(var s:segments)if(DEPENDENCY.matcher(s.quote()).find()){
            boolean blocking = explicitBlocker(s.quote());
            items.add(new BriefDraft.DecisionItem("dependency-"+s.source()+"-"+s.start(),"Delivery dependency","OPEN",blocking?"CRITICAL":"HIGH",
                blocking?"Source explicitly describes a delivery blocker; confirm its owner and resolution before proceeding.":"A prerequisite may block sequencing or delivery.","Who owns this dependency, when will it be satisfied, and what evidence will establish completion?",List.of(s.evidence(s.quote()))));
        }
        // Stable ordering: contradictions first, then open blockers, then recorded decisions.
        items.sort(Comparator.comparingInt(DecisionLedger::decisionRank)
            .thenComparingInt(item -> item.evidence().isEmpty() ? 1 : 0));
        return List.copyOf(items);
    }
    private static final Pattern EXPLICIT_BLOCKER=Pattern.compile("(?i)\\b(?:blocked by|cannot\\s+.{1,100}\\s+until|must\\s+.{1,100}\\s+before)\\b");
    private static final Pattern NEGATED_BLOCKER=Pattern.compile("(?i)\\b(?:not|never|no longer|may|might|could|if)\\b");
    static boolean explicitBlocker(String quote){
        return EXPLICIT_BLOCKER.matcher(quote).find() && !NEGATED_BLOCKER.matcher(quote).find() && !quote.contains("?");
    }
    static int decisionRank(BriefDraft.DecisionItem item){
        int status=switch(item.status()){
            case "CONFLICT" -> 0;
            case "OPEN" -> 10;
            case "RECORDED" -> 20;
            default -> 30;
        };
        int priority=switch(item.priority()){
            case "CRITICAL" -> 0;
            case "HIGH" -> 1;
            default -> 2;
        };
        return status+priority;
    }
    static boolean matches(Definition d,String quote){
        if(NON_COMMITMENT.matcher(quote).find())return false;
        var m=d.value().matcher(quote);
        if(!m.find())return false;
        if(d.key().equals("schedule")){
            String date=m.group(1);
            try{
                if(date.matches("\\d{4}-\\d{2}-\\d{2}"))LocalDate.parse(date);
                else {
                    var fmt=new java.time.format.DateTimeFormatterBuilder().parseCaseInsensitive()
                        .appendPattern("d MMM uuuu").toFormatter(Locale.ENGLISH)
                        .withResolverStyle(java.time.format.ResolverStyle.STRICT);
                    try{LocalDate.parse(date,fmt);}catch(java.time.DateTimeException ex){
                        var full=new java.time.format.DateTimeFormatterBuilder().parseCaseInsensitive()
                            .appendPattern("d MMMM uuuu").toFormatter(Locale.ENGLISH)
                            .withResolverStyle(java.time.format.ResolverStyle.STRICT);
                        LocalDate.parse(date,full);
                    }
                }
            }catch(java.time.DateTimeException ex){return false;}
        }
        if(d.key().equals("budget")&&!VALID_BUDGET.matcher(quote.strip()).matches())return false;
        if(d.key().equals("approver")&&UNASSIGNED.matcher(quote).find())return false;
        if(d.key().equals("acceptance")&&SUBJECTIVE_CRITERION.matcher(quote).find())return false;
        return true;
    }
    static boolean validDecision(String quote){
        return DEFINITIONS.stream().anyMatch(d->matches(d,quote));
    }
    static List<BriefDraft.AcceptanceItem> acceptance(List<BriefDraft.EvidenceItem> deliverables,List<BriefDraft.EvidenceItem> confirmed,List<BriefRequest.CriterionLink> links,List<String> issues){
        var explicit=confirmed.stream().filter(i->matches(DEFINITIONS.get(2),i.quote())).toList();
        var selected=new LinkedHashMap<BriefDraft.EvidenceItem,BriefDraft.EvidenceItem>();
        if(links!=null)for(var link:links){
            var output=deliverables.stream().filter(i->i.source().equals(link.deliverableSource())&&i.start()==link.deliverableStart()).findFirst();
            var criterion=explicit.stream().filter(i->i.source().equals(link.criterionSource())&&i.start()==link.criterionStart()).findFirst();
            if(output.isEmpty()||criterion.isEmpty()||selected.containsKey(output.get())){
                issues.add("An acceptance link could not be validated. Select a confirmed deliverable and an explicit source acceptance criterion.");
            }else selected.put(output.get(),criterion.get());
        }
        return deliverables.stream().map(d->{
            var linked=selected.get(d);
            return linked==null?new BriefDraft.AcceptanceItem(d,"REVIEW_REQUIRED",
                proposedCheck(d.quote()),
                explicit.isEmpty()?"No explicit project-wide criterion identified.":"Project-wide criteria exist; applicability to this output requires client review.",null)
                :new BriefDraft.AcceptanceItem(d,"CLIENT_CRITERION_LINKED",
                "Review the client-stated acceptance condition and verify it during delivery.",
                "Human-linked source evidence; applicability and successful completion have not been verified.",linked);
        }).toList();
    }
}
