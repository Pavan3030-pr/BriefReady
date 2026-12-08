package com.briefready.brief;

import java.util.*;
import java.util.regex.Pattern;

/** Questions are review prompts, not invented commitments. Rebuild from current findings after resolution. */
final class ClientQuestions {
    private record Prompt(int priority,String text){}
    private record Topic(Pattern pattern,int priority,String question){}
    private static Topic topic(String words,int priority,String question){
        return new Topic(Pattern.compile("(?i)\\b(?:"+words+")\\b"),priority,question);
    }
    private static final List<Topic> TOPICS=List.of(
        topic("budget|approved cost|affordable|commercial limit",10,"What spending limit and currency are approved, and which optional items depend on that limit?"),
        topic("deadline|due date|delivery date|deliver by|asap|soon",10,"What calendar date and milestone deadlines should the team commit to?"),
        topic("secure|security|privacy|sensitive|encryption|access control",20,"Which data must be protected, which roles may access it, and what security controls or acceptance tests are required?"),
        topic("fast|quickly|latency|performance|response time",20,"Which operation must be fast, what maximum response time is acceptable, and under what workload?"),
        topic("scalable|scale|capacity|concurrent",20,"How many simultaneous users or requests must be supported, and what peak-load target defines success?"),
        topic("either|or|optional|if|unless|depending|could|might|whether",25,"Which option is in scope, who decides, and what exact condition makes it mandatory?"),
        topic("modern|nice|professional|similar|best|intuitive|easy|simple",30,"Which screen or workflow is affected, which concrete design or usability criteria are required, and how will the client assess them?"),
        topic("report|export|dashboard|analytics",30,"Which fields, filters, output format and users are required for this feature?"),
        topic("login|authentication|password|account",20,"Which users need access, what sign-in method is required, and what permissions should each role have?"),
        topic("acceptance criteria|test|quality",20,"What observable result, test data and pass/fail threshold will demonstrate acceptance?"),
        topic("approver|sign-off|approved by",20,"Which named person or role owns final sign-off, and what approval evidence is required?")
    );
    private static String key(String text){
        return text.strip().toLowerCase(Locale.ROOT).replaceAll("\\s+"," ");
    }
    private static String quote(String text){return " For “"+text+"”";}
    private static void add(Map<String,Prompt> prompts,int priority,String text){
        prompts.putIfAbsent(key(text),new Prompt(priority,text));
    }
    static List<String> build(List<BriefDraft.Conflict> conflicts,List<BriefDraft.EvidenceItem> unclear,
                              List<BriefDraft.DecisionItem> ledger,List<String> issues){
        var prompts=new LinkedHashMap<String,Prompt>();
        var blocked=new HashSet<String>();
        for(var conflict:conflicts){
            blocked.add(conflict.first().source()+":"+conflict.first().start());
            blocked.add(conflict.second().source()+":"+conflict.second().start());
            add(prompts,0,conflict.question());
        }
        for(var issue:issues)add(prompts,1,issue);
        var covered=new HashSet<String>();
        for(var decision:ledger){
            if(decision.status().equals("RECORDED"))continue;
            // The conflict's exact choice already asks how to settle this decision.
            if(decision.status().equals("CONFLICT"))continue;
            var evidence=decision.evidence().stream().filter(item->
                unclear.stream().anyMatch(u->u.source().equals(item.source())&&u.start()==item.start())&&
                !blocked.contains(item.source()+":"+item.start())).toList();
            // Only standalone decision statements are fully covered by a ledger question.
            // A conditional feature mentioning budget still needs its own scope question.
            var standalone=evidence.stream().filter(i->i.quote().matches("(?i)^(?:budget|approved cost|deadline|delivery date|due date|acceptance criteria|approver|approved by|sign-off by)\\b.*")).toList();
            String context=standalone.isEmpty()?"": " Source: "+String.join(" / ",standalone.stream().map(i->"“"+i.quote()+"”").distinct().toList());
            add(prompts,decision.priority().equals("CRITICAL")?5:20,decision.question()+context);
            for(var i:standalone)covered.add(i.source()+":"+i.start());
        }
        for(var item:unclear){
            String identity=item.source()+":"+item.start();
            if(blocked.contains(identity)||covered.contains(identity))continue;
            String q=item.quote();
            var matches=TOPICS.stream().filter(t->t.pattern().matcher(q).find()).toList();
            if(matches.isEmpty())add(prompts,40,"What specific behavior, output or constraint should be agreed, and how will it be verified?"+quote(q));
            else{
                // Keep multiple distinct dimensions rather than silently dropping a second ambiguity.
                for(var t:matches)add(prompts,t.priority(),t.question()+quote(q));
            }
        }
        return prompts.values().stream().sorted(Comparator.comparingInt(Prompt::priority)).map(Prompt::text).toList();
    }
}
