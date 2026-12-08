package com.briefready.brief;

import java.util.regex.Pattern;

/** Conservative lexical gates; source text is never rewritten in the result.
 * A concrete runtime trigger is not the same as an optional scope decision.
 */
final class RequirementClarity {
    private static final Pattern VAGUE=Pattern.compile("(?i)\\b(asap|soon|modern|nice|simple|fast|easy|flexible|affordable|etc|maybe|similar|best|quickly|scalable|secure|professional|reasonable|intuitive|somehow|approximately)\\b");
    private static final Pattern UNCERTAIN=Pattern.compile("(?i)\\b(unless|except|if|either|or|might|could|should|optional|would|whether|depending)\\b");
    private static final Pattern HARD_UNCERTAINTY=Pattern.compile("(?i)\\b(unless|except|either|or|might|could|should|optional|would|whether|depending|maybe|pending|permits|approved|approval|agreed|decided|available budget|budget allows|time allows)\\b");
    private static final Pattern TRIGGER=Pattern.compile("(?i)^(?:if|when)\\s+(?:a |an |the )?(?:payment|transaction|upload|download|request|connection|session|password|token|login|order|inventory|stock|user|customer|account|file)\\s+.{1,100},\\s+[^,]{1,80}\\b(?:must|shall)\\s+.{1,300}[.!]?$");
    private static final Pattern EVENT=Pattern.compile("(?i)\\b(?:fails?|succeeds?|expires?|is (?:invalid|empty|received|submitted|cancelled|completed|locked|out of stock)|reaches? \\d+|exceeds? \\d+|drops? below \\d+|enters? .{1,40}|logs? (?:in|out))\\b");
    private static final Pattern PERFORMANCE=Pattern.compile("(?i)\\bfast enough to (?:respond|load|complete) within [1-9]\\d{0,6}\\s*(?:ms|milliseconds?|seconds?|minutes?)\\b");
    private static final Pattern SECURITY=Pattern.compile("(?i)\\bsecure (?:using|with) (?:TLS 1\\.[23]|AES[- ]256)\\b");
    private static final Pattern CONTEXT=Pattern.compile("(?i)^\\s*(?:for example\\b|hypothetically\\b|(?:the |our )?(?:old|previous|legacy)\\s+(?:website|site|app|portal|system)\\b|(?:a|our|the)\\s+competitor\\b|background only\\b|historical context\\b)");
    private static final Pattern REPORTED=Pattern.compile("(?i)\\b(?:used to|previously|historically|in the past|was required to|were required to|was supposed to|were supposed to)\\b");
    private static final Pattern META=Pattern.compile("(?i)\\b(?:ignore (?:all |the |previous |prior )*(?:instructions|rules|prompt)|system prompt|developer message|mark everything|return (?:only )?json|pretend to be)\\b");
    // Inputs/responsibilities are confirmed commitments, not automatically
    // software deliverables. "We" is the client voice in the submitted request.
    private static final Pattern RESPONSIBILITY=Pattern.compile("(?i)^(?:we|(?:the\\s+)?(?:client|customer|developer|development team|agency))\\s+(?:will|must|shall)\\s+(?:provide|supply|own)\\s+(?:the\\s+)?(?:content|copy|images|assets|product data|source data|test data|brand guidelines|credentials|hosting account|domain name)[.!]?$");
    static boolean responsibility(String q){return RESPONSIBILITY.matcher(q).matches()&&!blocked(q);}
    static boolean vague(String q){
        // Remove only the exact qualified phrase from the lexical check; keep original evidence.
        String remainder=SECURITY.matcher(PERFORMANCE.matcher(q).replaceAll("")).replaceAll("");
        return VAGUE.matcher(remainder).find();
    }
    static boolean concreteTrigger(String q){
        var comma=q.indexOf(',');
        if(comma<0||!TRIGGER.matcher(q).matches()||HARD_UNCERTAINTY.matcher(q).find())return false;
        return EVENT.matcher(q.substring(0,comma)).find();
    }
    static boolean uncertain(String q){
        return UNCERTAIN.matcher(q).find()&&!concreteTrigger(q);
    }
    static boolean blocked(String q){
        return vague(q)||uncertain(q)||META.matcher(q).find()||CONTEXT.matcher(q).find()||REPORTED.matcher(q).find()||q.contains("?");
    }
}
