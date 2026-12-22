package org.dynamisengine.literarynlp.text;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The lightweight baseline the rule-based segmenter is measured against: split sentences after
 * {@code . ! ?} (and any closing marks) followed by whitespace, and words at whitespace and
 * punctuation. It knows nothing about abbreviations, dialogue tags, ellipses or apostrophes.
 */
public final class BaselineSegmenter {
    private static final Pattern BOUNDARY = Pattern.compile("[.!?][\"'”’)\\]]*\\s+");
    private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{M}\\p{N}]+|[^\\s\\p{L}\\p{M}\\p{N}]");

    private BaselineSegmenter() {
    }

    /** Sentence spans {@code [start, end)} in UTF-16 units, trimmed of surrounding whitespace. */
    public static List<int[]> sentences(String text) {
        List<int[]> out = new ArrayList<>();
        int start = 0;
        Matcher m = BOUNDARY.matcher(text);
        while (m.find()) {
            int end = m.end();
            while (end > start && Character.isWhitespace(text.charAt(end - 1))) {
                end--;
            }
            addTrimmed(out, text, start, end);
            start = m.end();
        }
        addTrimmed(out, text, start, text.length());
        return out;
    }

    /** Word tokens as strings. */
    public static List<String> tokens(String text) {
        List<String> out = new ArrayList<>();
        Matcher m = WORD.matcher(text);
        while (m.find()) {
            out.add(m.group());
        }
        return out;
    }

    private static void addTrimmed(List<int[]> out, String text, int start, int end) {
        while (start < end && Character.isWhitespace(text.charAt(start))) {
            start++;
        }
        while (end > start && Character.isWhitespace(text.charAt(end - 1))) {
            end--;
        }
        if (end > start) {
            out.add(new int[] {start, end});
        }
    }
}
