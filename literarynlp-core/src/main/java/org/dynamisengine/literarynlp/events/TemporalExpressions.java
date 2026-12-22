package org.dynamisengine.literarynlp.events;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.dynamisengine.literarynlp.source.Book;
import org.dynamisengine.literarynlp.source.Citations;
import org.dynamisengine.literarynlp.text.Lexicon;
import org.dynamisengine.literarynlp.text.SegmentedParagraph;
import org.dynamisengine.literarynlp.text.Segmenter;
import org.dynamisengine.literarynlp.text.Token;

/**
 * Finds explicit dates, months, years, era dates, relative times and durations. Simple date
 * arithmetic is enough for the checks this library makes; a full temporal tagger such as HeidelTime
 * (GPL) is not used.
 */
public final class TemporalExpressions {
    private static final Map<String, Integer> NUMBER_WORDS = numberWords();
    private static final Map<String, Integer> ORDINALS = ordinals();
    private static final Map<String, int[]> UNITS = Map.of("day", new int[] {1, 1}, "days", new int[] {1, 1},
            "week", new int[] {7, 7}, "weeks", new int[] {7, 7}, "fortnight", new int[] {14, 14},
            "fortnights", new int[] {14, 14}, "month", new int[] {28, 31}, "months", new int[] {28, 31},
            "year", new int[] {365, 366}, "years", new int[] {365, 366});
    private static final Map<String, int[]> VAGUE = Map.of("some", new int[] {2, 10}, "several", new int[] {3, 9},
            "few", new int[] {2, 5}, "many", new int[] {5, 60}, "couple", new int[] {2, 3});
    private static final Set<String> SEASONS = Set.of("winter", "summer", "spring", "autumn", "fall");
    private static final Set<String> RELATIVE_HEADS = Set.of("winter", "summer", "spring", "autumn", "year", "week",
            "month", "night", "morning", "evening", "day", "season");

    private TemporalExpressions() {
    }

    /** All expressions of a segmented book, in reading order. */
    public static List<TimeExpression> find(Book book, Segmenter.SegmentedBook seg) {
        List<TimeExpression> out = new ArrayList<>();
        for (SegmentedParagraph p : seg.paragraphs()) {
            out.addAll(find(book, p));
        }
        return out;
    }

    /** Expressions of one paragraph. */
    public static List<TimeExpression> find(Book book, SegmentedParagraph p) {
        List<TimeExpression> out = new ArrayList<>();
        List<Token> ts = p.tokens();
        int i = 0;
        while (i < ts.size()) {
            int consumed = match(book, p, ts, i, out);
            i = consumed > i ? consumed : i + 1;
        }
        return out;
    }

    private static int match(Book book, SegmentedParagraph p, List<Token> ts, int i, List<TimeExpression> out) {
        Token t = ts.get(i);
        String k = t.key();
        // 3 March 1871 / 3 March
        Integer day = dayNumber(t);
        if (day != null && i + 1 < ts.size() && month(ts.get(i + 1)) != null) {
            int month = month(ts.get(i + 1));
            Integer year = i + 2 < ts.size() ? yearNumber(ts.get(i + 2)) : null;
            int end = year != null ? i + 3 : i + 2;
            out.add(expr(book, p, i, end, year != null ? TimeExpression.Kind.ABSOLUTE : TimeExpression.Kind.ABSOLUTE_NO_YEAR,
                    year, month, day, null, null, 0, true, null, null, null));
            return end;
        }
        // March 3, 1871 / March 3 / August 1860 / July
        Integer month = month(t);
        if (month != null && !(k.equals("may") && !t.isCapitalised())) {
            if (k.equals("may") && i + 1 < ts.size() && Lexicon.PRONOUNS.containsKey(ts.get(i + 1).key())) {
                return i + 1;
            }
            if (i + 1 < ts.size() && dayNumber(ts.get(i + 1)) != null && yearNumber(ts.get(i + 1)) == null) {
                int d = dayNumber(ts.get(i + 1));
                int j = i + 2;
                if (j < ts.size() && ts.get(j).text().equals(",")) {
                    j++;
                }
                Integer year = j < ts.size() ? yearNumber(ts.get(j)) : null;
                int end = year != null ? j + 1 : i + 2;
                out.add(expr(book, p, i, end, year != null ? TimeExpression.Kind.ABSOLUTE : TimeExpression.Kind.ABSOLUTE_NO_YEAR,
                        year, month, d, null, null, 0, true, null, null, null));
                return end;
            }
            Integer year = i + 1 < ts.size() ? yearNumber(ts.get(i + 1)) : null;
            int end = year != null ? i + 2 : i + 1;
            out.add(expr(book, p, i, end, TimeExpression.Kind.MONTH, year, month, null, null, null, 0, true, null, null, null));
            return end;
        }
        // the first of May
        if (k.equals("the") && i + 3 < ts.size() && ORDINALS.containsKey(ts.get(i + 1).key())
                && ts.get(i + 2).key().equals("of") && month(ts.get(i + 3)) != null) {
            int m = month(ts.get(i + 3));
            Integer year = i + 4 < ts.size() ? yearNumber(ts.get(i + 4)) : null;
            int end = year != null ? i + 5 : i + 4;
            out.add(expr(book, p, i, end, year != null ? TimeExpression.Kind.ABSOLUTE : TimeExpression.Kind.ABSOLUTE_NO_YEAR,
                    year, m, ORDINALS.get(ts.get(i + 1).key()), null, null, 0, true, null, null, null));
            return end;
        }
        // in 1801
        Integer year = yearNumber(t);
        if (year != null && i > 0 && Set.of("in", "of", "since", "until", "till", "by", "before", "after", "from")
                .contains(ts.get(i - 1).key())) {
            out.add(expr(book, p, i, i + 1, TimeExpression.Kind.YEAR, year, null, null, null, null, 0, true, null, null, null));
            return i + 1;
        }
        // Meiji 4, Bunkyū 3
        if (t.kind() == Token.Kind.WORD && t.isCapitalised() && i + 1 < ts.size()
                && ts.get(i + 1).kind() == Token.Kind.NUMBER && month(t) == null
                && !Lexicon.NUMBERED_NOUNS.contains(k) && !Lexicon.COMMON_CAPITALISED.contains(k)
                && !Lexicon.DAYS.contains(k) && !Lexicon.TITLES.containsKey(k)) {
            Integer n = parseInt(ts.get(i + 1).text());
            if (n != null && n > 0 && n < 100) {
                out.add(expr(book, p, i, i + 2, TimeExpression.Kind.ERA, null, null, null, null, null, 0, true,
                        t.text(), n, null));
                return i + 2;
            }
        }
        // last winter, next year, that night
        if ((k.equals("last") || k.equals("next") || k.equals("previous") || k.equals("following"))
                && i + 1 < ts.size() && RELATIVE_HEADS.contains(ts.get(i + 1).key())) {
            String head = ts.get(i + 1).key();
            int dir = k.equals("last") || k.equals("previous") ? -1 : 1;
            int[] span = UNITS.getOrDefault(head, null);
            out.add(expr(book, p, i, i + 2, TimeExpression.Kind.RELATIVE, null, null, null,
                    span != null ? span[0] : null, span != null ? span[1] : null, dir, span != null, null, null,
                    SEASONS.contains(head) ? head : null));
            return i + 2;
        }
        // some days later, a few days later, two days later, three weeks ago, for three days
        int j = i;
        int[] quantity = null;
        boolean exact = true;
        if (k.equals("a") && j + 1 < ts.size() && (ts.get(j + 1).key().equals("few") || ts.get(j + 1).key().equals("couple"))) {
            quantity = VAGUE.get(ts.get(j + 1).key());
            exact = false;
            j += 2;
            if (j < ts.size() && ts.get(j).key().equals("of")) {
                j++;
            }
        } else if (VAGUE.containsKey(k) && !k.equals("few") && !k.equals("couple")) {
            quantity = VAGUE.get(k);
            exact = false;
            j += 1;
        } else if (numberValue(t) != null) {
            int n = numberValue(t);
            quantity = new int[] {n, n};
            j += 1;
        } else if (k.equals("a") || k.equals("one")) {
            quantity = new int[] {1, 1};
            j += 1;
        }
        if (quantity != null && j < ts.size() && UNITS.containsKey(ts.get(j).key())) {
            int[] unit = UNITS.get(ts.get(j).key());
            int min = quantity[0] * unit[0];
            int max = quantity[1] * unit[1];
            exact &= unit[0] == unit[1];
            int end = j + 1;
            String after = end < ts.size() ? ts.get(end).key() : "";
            if (after.equals("later") || after.equals("after") || after.equals("afterwards") || after.equals("on")) {
                out.add(expr(book, p, i, end + 1, TimeExpression.Kind.RELATIVE, null, null, null, min, max, 1, exact,
                        null, null, null));
                return end + 1;
            }
            if (after.equals("ago") || after.equals("before") || after.equals("earlier")) {
                out.add(expr(book, p, i, end + 1, TimeExpression.Kind.RELATIVE, null, null, null, min, max, -1, exact,
                        null, null, null));
                return end + 1;
            }
            out.add(expr(book, p, i, end, TimeExpression.Kind.DURATION, null, null, null, min, max, 0, exact, null, null, null));
            return end;
        }
        // the next day, the following morning
        if (k.equals("the") && i + 2 < ts.size() && (ts.get(i + 1).key().equals("next") || ts.get(i + 1).key().equals("following"))
                && RELATIVE_HEADS.contains(ts.get(i + 2).key())) {
            out.add(expr(book, p, i, i + 3, TimeExpression.Kind.RELATIVE, null, null, null, 1, 1, 1, true, null, null, null));
            return i + 3;
        }
        return i;
    }

    private static TimeExpression expr(Book book, SegmentedParagraph p, int from, int to, TimeExpression.Kind kind,
                                       Integer year, Integer month, Integer day, Integer min, Integer max, int dir,
                                       boolean exact, String era, Integer eraYear, String season) {
        List<Token> ts = p.tokens();
        return new TimeExpression(Citations.of(book, p.paragraphId(), ts.get(from).start(), ts.get(to - 1).end()), kind,
                year, month, day, min, max, dir, exact, era, eraYear, season, p.sentenceOf(from).index());
    }

    static Integer month(Token t) {
        if (t.kind() != Token.Kind.WORD || !t.isCapitalised()) {
            return null;
        }
        return Lexicon.MONTHS.get(t.key());
    }

    static Integer dayNumber(Token t) {
        if (t.kind() != Token.Kind.NUMBER) {
            return null;
        }
        String s = t.text().replaceAll("(st|nd|rd|th)$", "");
        Integer n = parseInt(s);
        return n != null && n >= 1 && n <= 31 ? n : null;
    }

    static Integer yearNumber(Token t) {
        if (t.kind() != Token.Kind.NUMBER || t.text().length() != 4) {
            return null;
        }
        Integer n = parseInt(t.text());
        return n != null && n >= 1000 && n <= 2200 ? n : null;
    }

    static Integer parseInt(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Value of a number token or number word ("three", "forty-eight"), or null. */
    public static Integer numberValue(Token t) {
        if (t.kind() == Token.Kind.NUMBER) {
            return parseInt(t.text());
        }
        return t.kind() == Token.Kind.WORD ? wordNumber(t.key()) : null;
    }

    /** Value of a number word, or null. */
    public static Integer wordNumber(String key) {
        Integer v = NUMBER_WORDS.get(key);
        if (v != null) {
            return v;
        }
        int dash = key.indexOf('-');
        if (dash > 0) {
            Integer tens = NUMBER_WORDS.get(key.substring(0, dash));
            Integer units = NUMBER_WORDS.get(key.substring(dash + 1));
            if (tens != null && units != null && tens % 10 == 0 && tens >= 20 && units < 10) {
                return tens + units;
            }
        }
        return null;
    }

    private static Map<String, Integer> numberWords() {
        String[] small = {"zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten",
            "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen"};
        java.util.HashMap<String, Integer> m = new java.util.HashMap<>();
        for (int i = 0; i < small.length; i++) {
            m.put(small[i], i);
        }
        String[] tens = {"twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety"};
        for (int i = 0; i < tens.length; i++) {
            m.put(tens[i], (i + 2) * 10);
        }
        m.put("hundred", 100);
        return Map.copyOf(m);
    }

    private static Map<String, Integer> ordinals() {
        String[] words = {"first", "second", "third", "fourth", "fifth", "sixth", "seventh", "eighth", "ninth", "tenth",
            "eleventh", "twelfth", "thirteenth", "fourteenth", "fifteenth", "sixteenth", "seventeenth", "eighteenth",
            "nineteenth", "twentieth"};
        java.util.HashMap<String, Integer> m = new java.util.HashMap<>();
        for (int i = 0; i < words.length; i++) {
            m.put(words[i], i + 1);
        }
        m.put("twenty-first", 21);
        m.put("twenty-second", 22);
        m.put("twenty-third", 23);
        m.put("thirtieth", 30);
        m.put("thirty-first", 31);
        for (int i = 1; i <= 31; i++) {
            String suffix = (i % 10 == 1 && i != 11) ? "st" : (i % 10 == 2 && i != 12) ? "nd" : (i % 10 == 3 && i != 13) ? "rd" : "th";
            m.put(i + suffix, i);
        }
        return Map.copyOf(m);
    }
}
