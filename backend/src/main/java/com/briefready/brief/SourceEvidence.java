package com.briefready.brief;

import java.util.*;
import java.util.regex.Pattern;

final class SourceEvidence {
    private static final Pattern SEPARATOR=Pattern.compile("(?<=[.!?])\\s+|[\\r\\n]+|;\\s*(?=(?i:(?:build|create|implement|add|provide|deliver|include|enable|support|develop)\\s+))");
    private static final String VERBS="build|create|implement|add|provide|deliver|include|enable|support|develop";
    private static final Pattern IMPERATIVE_START=Pattern.compile("(?i)^(?:"+VERBS+")\\s+");
    private static final Pattern INDEPENDENT_AND=Pattern.compile("(?i)\\s+and\\s+(?=(?:"+VERBS+")\\s+)");
    private static final Pattern UNSAFE_SPLIT=Pattern.compile("(?i)\\b(?:not|never|no|without|exclude|prohibit|only|neither|unless)\\b|[\"“”'‘’:]");
    // Deliberately narrow grammar: an explicit positive quantified website request,
    // optionally qualified by a vague design adjective and/or an urgent deadline.
    // A wider or conditional sentence is never partially promoted by this rule.
    private static final String NUMBER="[1-9]\\d{0,5}|one|two|three|four|five|six|seven|eight|nine|ten";
    private static final Pattern MIXED_WEBSITE=Pattern.compile("(?i)^(?:build|create|develop)\\s+(?:a|an|the)\\s+(?:(modern|nice|professional|simple|intuitive)\\s+)?((?:"+NUMBER+")-page\\s+website)(?:\\s+(ASAP|soon))?[.!]?$");
    enum Kind { NORMAL, QUANTIFIED_OUTPUT, VAGUE_QUALIFIER }
    record Segment(int id,String quote,String source,int start,int end,Kind kind,String context) {
        Segment(int id,String quote,String source,int start,int end){this(id,quote,source,start,end,Kind.NORMAL,quote);}
        BriefDraft.EvidenceItem evidence(String text){return new BriefDraft.EvidenceItem(text,quote,source,start,end);}
    }
    static List<Segment> segments(String request,String clarification){
        var result=new ArrayList<Segment>();
        add(result,request,"REQUEST");
        add(result,clarification,"CLARIFICATION");
        return List.copyOf(result);
    }
    private static void add(List<Segment> out,String source,String kind){
        if(source==null||source.isBlank())return;
        var matcher=SEPARATOR.matcher(source);
        int start=0;
        while(matcher.find()){append(out,source,kind,start,matcher.start());start=matcher.end();}
        append(out,source,kind,start,source.length());
    }
    private static void emit(List<Segment> out,String text,String kind,int start,int end,Kind classification,String context){
        while(start<end&&Character.isWhitespace(text.charAt(start)))start++;
        while(end>start&&Character.isWhitespace(text.charAt(end-1)))end--;
        if(start<end)out.add(new Segment(out.size(),text.substring(start,end),kind,start,end,classification,context));
    }
    private static void append(List<Segment> out,String text,String kind,int start,int end){
        while(start<end&&Character.isWhitespace(text.charAt(start)))start++;
        while(end>start&&Character.isWhitespace(text.charAt(end-1)))end--;
        if(start>=end)return;
        String sentence=text.substring(start,end);
        var mixed=MIXED_WEBSITE.matcher(sentence);
        if(mixed.matches()&&(mixed.group(1)!=null||mixed.group(3)!=null)){
            if(mixed.group(1)!=null)emit(out,text,kind,start+mixed.start(1),start+mixed.end(1),Kind.VAGUE_QUALIFIER,sentence);
            emit(out,text,kind,start+mixed.start(2),start+mixed.end(2),Kind.QUANTIFIED_OUTPUT,sentence);
            if(mixed.group(3)!=null)emit(out,text,kind,start+mixed.start(3),start+mixed.end(3),Kind.VAGUE_QUALIFIER,sentence);
            return;
        }
        // Split only a series of independent positive imperatives. Keep negation,
        // alternatives, conditions, historical references and quoted text intact.
        if(sentence.length()<=1000&&IMPERATIVE_START.matcher(sentence).find()
            &&!RequirementClarity.blocked(sentence)&&!UNSAFE_SPLIT.matcher(sentence).find()){
            var conjunction=INDEPENDENT_AND.matcher(sentence);
            int position=0;
            while(conjunction.find()){
                emit(out,text,kind,start+position,start+conjunction.start(),Kind.NORMAL,sentence);
                position=conjunction.end();
            }
            if(position>0){emit(out,text,kind,start+position,end,Kind.NORMAL,sentence);return;}
        }
        emit(out,text,kind,start,end,Kind.NORMAL,sentence);
    }
}
