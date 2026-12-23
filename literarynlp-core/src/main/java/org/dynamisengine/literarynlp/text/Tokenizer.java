package org.dynamisengine.literarynlp.text;

import java.util.ArrayList;
import java.util.List;

/**
 * Rule-based English tokenizer for fiction.
 *
 * <p>Policy, chosen so names stay intact and offsets stay exact:
 * <ul>
 *   <li>contractions stay whole ("don't", "you'll", "I'm", "o'clock", "O'Brien");</li>
 *   <li>a clitic {@code 's} is split off ("Mara's" gives "Mara" + "'s"), except after pronouns and
 *       wh-words where it means "is" or "has" ("It's", "Who's", "Let's");</li>
 *   <li>a free-standing apostrophe after a plural ("the boys' boots") is its own {@code QUOTE} token;
 *       the quote detector later decides whether it is a closing mark;</li>
 *   <li>word-initial elisions keep their apostrophe ("'Tis", "'Twas", "'em");</li>
 *   <li>titles, initials and dotted abbreviations keep their full stop ("Mr.", "J.", "p.m."), and so do
 *   number abbreviations before a numeral ("No. 7", "Mk. IV");</li>
 *   <li>internal hyphens join ("forty-eight", "a-cold"); decimals and thousands separators join;</li>
 *   <li>runs of Han, Hiragana and Katakana form one token; emoji keep their modifiers.</li>
 * </ul>
 * Both straight (') and curly (U+2019) apostrophes are handled the same way.
 */
public final class Tokenizer {
    private Tokenizer() {
    }

    /** Tokenizes one paragraph. */
    public static List<Token> tokenize(String text) {
        List<Token> out = new ArrayList<>();
        int i = 0;
        int n = text.length();
        while (i < n) {
            int cp = text.codePointAt(i);
            if (isSpace(cp)) {
                i += Character.charCount(cp);
                continue;
            }
            int start = i;
            if (isCjk(cp)) {
                while (i < n && (isCjk(text.codePointAt(i)) || isMark(text.codePointAt(i)))) {
                    i += Character.charCount(text.codePointAt(i));
                }
                add(out, text, start, i, Token.Kind.CJK);
                continue;
            }
            if (isApostrophe(cp)) {
                int elisionEnd = elisionEnd(text, i, out);
                if (elisionEnd > 0) {
                    i = scanWord(text, elisionEnd);
                    add(out, text, start, i, Token.Kind.WORD);
                    continue;
                }
                if (isCliticS(text, i) && !out.isEmpty() && out.getLast().end() == i && out.getLast().isWordLike()) {
                    add(out, text, i, i + 2, Token.Kind.WORD);
                    i += 2;
                    continue;
                }
                add(out, text, i, i + 1, Token.Kind.QUOTE);
                i++;
                continue;
            }
            if (isWordChar(cp)) {
                int end = scanWord(text, i);
                int abbrevEnd = abbreviationEnd(text, start, end);
                if (abbrevEnd > end) {
                    add(out, text, start, abbrevEnd, Token.Kind.ABBREVIATION);
                    i = abbrevEnd;
                } else {
                    add(out, text, start, end, isNumber(text, start, end) ? Token.Kind.NUMBER : Token.Kind.WORD);
                    i = end;
                }
                continue;
            }
            if (cp == '.') {
                int j = i;
                while (j < n && text.charAt(j) == '.') {
                    j++;
                }
                add(out, text, i, j, j - i >= 2 ? Token.Kind.ELLIPSIS : Token.Kind.PUNCT);
                i = j;
                continue;
            }
            if (cp == 0x2026) {
                add(out, text, i, i + 1, Token.Kind.ELLIPSIS);
                i++;
                continue;
            }
            if (cp == '-' && i + 1 < n && text.charAt(i + 1) == '-') {
                int j = i;
                while (j < n && text.charAt(j) == '-') {
                    j++;
                }
                add(out, text, i, j, Token.Kind.DASH);
                i = j;
                continue;
            }
            if (cp == 0x2014 || cp == 0x2013 || cp == 0x2015) {
                add(out, text, i, i + 1, Token.Kind.DASH);
                i++;
                continue;
            }
            if (isQuoteChar(cp)) {
                add(out, text, i, i + Character.charCount(cp), Token.Kind.QUOTE);
                i += Character.charCount(cp);
                continue;
            }
            int len = Character.charCount(cp);
            int j = i + len;
            while (j < n && isAttached(text.codePointAt(j))) {
                int next = text.codePointAt(j);
                j += Character.charCount(next);
                if (next == 0x200D && j < n) {
                    j += Character.charCount(text.codePointAt(j));
                }
            }
            add(out, text, i, j, isPunctuation(cp) ? Token.Kind.PUNCT : Token.Kind.SYMBOL);
            i = j;
        }
        return out;
    }

    private static void add(List<Token> out, String text, int start, int end, Token.Kind kind) {
        out.add(new Token(out.size(), start, end, text.substring(start, end), kind));
    }

    /** Scans letters, digits and marks with internal apostrophes, hyphens, decimal points and separators. */
    private static int scanWord(String text, int i) {
        int n = text.length();
        int wordStart = i;
        while (i < n) {
            int cp = text.codePointAt(i);
            if (isWordChar(cp) || isMark(cp)) {
                i += Character.charCount(cp);
                continue;
            }
            if (isApostrophe(cp) && i + 1 < n && Character.isLetter(text.codePointAt(i + 1)) && i > wordStart) {
                if (isCliticS(text, i)) {
                    String before = Lexicon.key(text.substring(wordStart, i));
                    if (!Lexicon.KEEP_S.contains(before)) {
                        return i;
                    }
                }
                i++;
                continue;
            }
            if ((cp == '-' || cp == 0x2010) && i + 1 < n && i > wordStart && Character.isLetterOrDigit(text.codePointAt(i + 1))
                    && !(i + 1 < n && text.charAt(i + 1) == '-')) {
                i++;
                continue;
            }
            if ((cp == '.' || cp == ',') && i > wordStart && i + 1 < n && Character.isDigit(text.charAt(i - 1))
                    && Character.isDigit(text.charAt(i + 1))) {
                i++;
                continue;
            }
            break;
        }
        return i;
    }

    /** {@code 's} or {@code ’s} followed by a non-letter. */
    private static boolean isCliticS(String text, int i) {
        if (i + 1 >= text.length() || !isApostrophe(text.charAt(i))) {
            return false;
        }
        char s = text.charAt(i + 1);
        if (s != 's' && s != 'S') {
            return false;
        }
        return i + 2 >= text.length() || !Character.isLetterOrDigit(text.codePointAt(i + 2));
    }

    /** If an apostrophe at {@code i} opens a known elision ("'Tis"), returns where its letters start. */
    private static int elisionEnd(String text, int i, List<Token> out) {
        if (!out.isEmpty() && out.getLast().end() == i && out.getLast().isWordLike()) {
            return -1;
        }
        int j = i + 1;
        while (j < text.length() && Character.isLetter(text.codePointAt(j))) {
            j += Character.charCount(text.codePointAt(j));
        }
        if (j == i + 1) {
            return -1;
        }
        String letters = Lexicon.key(text.substring(i + 1, j));
        return Lexicon.ELISIONS.contains(letters) ? i + 1 : -1;
    }

    /** Extends a word through a trailing full stop when it is a title, initial or dotted abbreviation. */
    private static int abbreviationEnd(String text, int start, int end) {
        int n = text.length();
        if (end >= n || text.charAt(end) != '.') {
            return end;
        }
        // Dotted forms such as p.m., a.m., e.g., i.e., U.S.
        int j = start;
        int letters = 0;
        while (j + 1 < n && Character.isLetter(text.charAt(j)) && text.charAt(j + 1) == '.') {
            letters++;
            j += 2;
        }
        if (letters >= 2 && (j >= n || !Character.isLetter(text.charAt(j)))) {
            return j;
        }
        String word = text.substring(start, end);
        String key = Lexicon.key(word);
        if (Lexicon.TITLE_ABBREVIATIONS.contains(key) || Lexicon.OTHER_ABBREVIATIONS.contains(key)) {
            return end + 1;
        }
        if (Lexicon.NUMBER_ABBREVIATIONS.contains(key) && numeralFollows(text, end + 1, !key.startsWith("no"))) {
            return end + 1;
        }
        if (word.length() == 1 && Character.isUpperCase(word.charAt(0))) {
            int k = end + 1;
            while (k < n && text.charAt(k) == ' ') {
                k++;
            }
            boolean capitalFollows = k < n && k > end + 1 && Character.isUpperCase(text.charAt(k));
            // "A." and "I." are usually a word and a full stop ("He got an A."). They are initials only
            // after a title ("Prof. A. N. Okada") or before another initial ("A. N. Okada").
            boolean english = word.equals("I") || word.equals("A");
            boolean initialFollows = capitalFollows && k + 1 < n && text.charAt(k + 1) == '.'
                    && (k + 2 >= n || !Character.isLetter(text.charAt(k + 2)));
            if (capitalFollows && (!english || initialFollows || titleBefore(text, start))) {
                return end + 1;
            }
        }
        return end;
    }

    /** True when, after spaces, a numeral follows: digits, or with {@code roman} an upper-case Roman numeral. */
    private static boolean numeralFollows(String text, int from, boolean roman) {
        int n = text.length();
        int k = from;
        while (k < n && text.charAt(k) == ' ') {
            k++;
        }
        if (k == from || k >= n) {
            return false;
        }
        int e = k;
        if (Character.isDigit(text.charAt(k))) {
            return true;
        }
        while (roman && e < n && "IVXLCDM".indexOf(text.charAt(e)) >= 0) {
            e++;
        }
        return e > k && (e >= n || !Character.isLetter(text.charAt(e)));
    }

    /** True when the text just before {@code start} is a title abbreviation with its full stop. */
    private static boolean titleBefore(String text, int start) {
        int k = start - 1;
        while (k >= 0 && text.charAt(k) == ' ') {
            k--;
        }
        if (k < 1 || k == start - 1 || text.charAt(k) != '.') {
            return false;
        }
        int e = k;
        while (k > 0 && Character.isLetter(text.charAt(k - 1))) {
            k--;
        }
        return Lexicon.TITLE_ABBREVIATIONS.contains(Lexicon.key(text.substring(k, e)));
    }

    private static boolean isNumber(String text, int start, int end) {
        for (int i = start; i < end; i++) {
            char c = text.charAt(i);
            if (!Character.isDigit(c) && c != '.' && c != ',') {
                return false;
            }
        }
        return true;
    }

    static boolean isApostrophe(int cp) {
        return cp == '\'' || cp == 0x2019;
    }

    static boolean isQuoteChar(int cp) {
        return cp == '"' || cp == 0x201C || cp == 0x201D || cp == 0x201E || cp == 0x201F || cp == 0x2018
                || cp == 0x201A || cp == 0x201B || cp == 0x00AB || cp == 0x00BB || cp == 0x300C || cp == 0x300D
                || cp == 0x300E || cp == 0x300F || cp == '\'' || cp == 0x2019;
    }

    private static boolean isWordChar(int cp) {
        return Character.isLetterOrDigit(cp) && !isCjk(cp);
    }

    private static boolean isMark(int cp) {
        int t = Character.getType(cp);
        return t == Character.NON_SPACING_MARK || t == Character.ENCLOSING_MARK || t == Character.COMBINING_SPACING_MARK;
    }

    private static boolean isAttached(int cp) {
        return isMark(cp) || cp == 0x200D || (cp >= 0xFE00 && cp <= 0xFE0F) || (cp >= 0x1F3FB && cp <= 0x1F3FF)
                || (cp >= 0xE0020 && cp <= 0xE007F);
    }

    static boolean isCjk(int cp) {
        Character.UnicodeScript script = Character.UnicodeScript.of(cp);
        return script == Character.UnicodeScript.HAN || script == Character.UnicodeScript.HIRAGANA
                || script == Character.UnicodeScript.KATAKANA || cp == 0x30FC || cp == 0x3005;
    }

    private static boolean isSpace(int cp) {
        return Character.isWhitespace(cp) || cp == 0x00A0 || cp == 0x2007 || cp == 0x202F || cp == 0x3000;
    }

    private static boolean isPunctuation(int cp) {
        int t = Character.getType(cp);
        return t == Character.OTHER_PUNCTUATION || t == Character.START_PUNCTUATION || t == Character.END_PUNCTUATION
                || t == Character.CONNECTOR_PUNCTUATION || t == Character.DASH_PUNCTUATION
                || t == Character.INITIAL_QUOTE_PUNCTUATION || t == Character.FINAL_QUOTE_PUNCTUATION;
    }
}
