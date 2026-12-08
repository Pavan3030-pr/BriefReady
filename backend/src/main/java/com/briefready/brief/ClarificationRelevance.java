package com.briefready.brief;

import java.util.*;
import java.util.regex.Pattern;

/** Conservative, source-bound relevance checks. A human link alone is not semantic proof.
 * Unknown or partially answered dimensions remain open. No generated requirement is promoted.
 */
final class ClarificationRelevance {
    record Dimension(String name,Pattern question,Pattern answer){}
    private static Pattern words(String regex){return Pattern.compile("(?i)\\b(?:"+regex+")\\b");}
    private static Dimension dimension(String name,String question,String answer){
        return new Dimension(name,words(question),words(answer));
    }
    private static final List<Dimension> DIMENSIONS=List.of(
        dimension("design and usability","modern|nice|professional|intuitive|easy|simple|similar|best",
            "(?:one|two|three|four|five|six|[1-9]\\d?)[- ]column(?: layout)?|WCAG 2\\.[12] AA|(?:font size|text size) (?:of )?\\d+\\s*(?:px|pt)|(?:contrast ratio) (?:of |at least )?\\d+(?:\\.\\d+)?:1"),
        dimension("performance","fast|quickly|latency|performance|response time",
            "(?:within|under|at most|less than|no more than)\\s+[1-9]\\d*(?:\\.\\d+)?\\s*(?:ms|milliseconds?|seconds?|minutes?)"),
        dimension("security","secure|security|privacy|sensitive",
            "TLS 1\\.[23]|AES[- ]256|multi[- ]factor authentication|MFA|role[- ]based access control|RBAC|encrypted at rest"),
        dimension("capacity","scalable|scale|capacity",
            "[1-9]\\d*(?:,\\d{3})*\\s+(?:concurrent users|simultaneous users|requests per second|requests/second)"),
        dimension("schedule","asap|soon|deadline|delivery date|due date",
            "(?:deadline|delivery date|due date|deliver by)\\s*(?:is|:|=|on)?\\s*\\d{4}-\\d{2}-\\d{2}"),
        dimension("budget","affordable|flexible|budget|approved cost",
            "(?:budget|approved cost)\\s*(?:is|:|=|of)?\\s*(?:(?:INR|USD|EUR|GBP)\\s*\\d[\\d,.]*|\\d[\\d,.]*\\s*(?:INR|USD|EUR|GBP|rupees))")
    );
    private static final List<Pattern> ANCHORS=List.of(
        words("dashboard|analytics dashboard"),words("report|reports|reporting"),
        words("export|exports|exporting"),words("login|sign[- ]in|authentication"),
        words("checkout|payment|payments"),words("search"),words("chat|chatbot"),
        words("invoice|invoices"),words("notification|notifications"),
        words("contact form"),words("API|endpoint|endpoints"),words("upload|uploads"),
        words("menu|catalogue|catalog"),words("booking|appointments"),words("inventory|stock"));
    private static final Pattern UNRESOLVED_SCOPE=words("if|unless|either|or|depending|optional|whether|might|could|maybe");
    private static final Pattern NON_ANSWER=words("not|never|without|no|exclude|prohibit|ignore|hypothetical|example");
    static List<String> missing(String original,String answer){return missing(original,answer,original);}
    static List<String> missing(String original,String answer,String context){
        var missing=new LinkedHashSet<String>();
        var dimensions=DIMENSIONS.stream().filter(d->d.question().matcher(original).find()).toList();
        if(NON_ANSWER.matcher(answer).find()||RequirementClarity.blocked(answer))
            return List.of("a positive, explicit client answer");
        for(var d:dimensions){
            boolean valid=d.answer().matcher(answer).find();
            if(valid&&(d.name().equals("schedule")||d.name().equals("budget")))valid=DecisionLedger.validDecision(answer);
            if(!valid)missing.add(d.name());
        }
        var anchors=ANCHORS.stream().filter(a->a.matcher(original).find()).toList();
        if(!anchors.isEmpty()&&anchors.stream().anyMatch(a->!a.matcher(answer).find()))
            missing.add("the original feature or operation");
        // A design qualifier extracted from a quantified website sentence
        // still refers to that website, not any unrelated screen or system.
        if(!original.equals(context)&&words("modern|nice|professional|simple|intuitive").matcher(original).matches()
            &&words("website").matcher(context).find()&&!words("website|site").matcher(answer).find())
            missing.add("the original website");
        // An explicit conditional/alternative decision is not established merely by a
        // related capability. Keep it open until a reviewer obtains an unambiguous restatement.
        if(UNRESOLVED_SCOPE.matcher(original).find())missing.add("the conditional scope or alternative");
        if(dimensions.isEmpty()&&anchors.isEmpty())missing.add("the intended behavior");
        if(dimensions.isEmpty()&&!anchors.isEmpty())missing.add("a measurable clarification of the intended behavior");
        return List.copyOf(missing);
    }
}
