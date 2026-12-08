package com.briefready.brief;
import java.util.*;
import java.util.regex.Pattern;
final class SourceEvidence {
    private static final Pattern SEPARATOR = Pattern.compile("(?<=[.!?])\\s+|[\\r\\n]+|;\\s*(?=(?i:(?:build|create|implement|add|provide|deliver|include|enable|support|develop)\\s+))");
    record Segment(int id, String quote, String source, int start, int end) {
        BriefDraft.EvidenceItem evidence(String text) {
            return new BriefDraft.EvidenceItem(text,quote,source,start,end);
        }
    }
    static List<Segment> segments(String request, String clarification) {
        var result = new ArrayList<Segment>();
        add(result,request,"REQUEST");
        add(result,clarification,"CLARIFICATION");
        return List.copyOf(result);
    }
    private static void add(List<Segment> out, String source, String kind) {
        if(source==null || source.isBlank()) return;
        var matcher=SEPARATOR.matcher(source);
        int start=0;
        while(matcher.find()) { append(out,source,kind,start,matcher.start()); start=matcher.end(); }
        append(out,source,kind,start,source.length());
    }
    private static void append(List<Segment> out,String text,String kind,int start,int end) {
        while(start<end && Character.isWhitespace(text.charAt(start))) start++;
        while(end>start && Character.isWhitespace(text.charAt(end-1))) end--;
        if(start<end) out.add(new Segment(out.size(),text.substring(start,end),kind,start,end));
    }
}
