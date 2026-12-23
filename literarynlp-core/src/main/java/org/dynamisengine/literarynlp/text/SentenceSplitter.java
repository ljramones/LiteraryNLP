package org.dynamisengine.literarynlp.text;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Rule-based sentence boundaries for fiction, working on tokens and quotation roles.
 *
 * <p>A boundary candidate is a full stop, question or exclamation mark, ellipsis, CJK full stop, a
 * non-title abbreviation, or an interrupting dash directly before a closing quotation mark. Closing
 * marks and brackets after it are absorbed into the sentence. The boundary is kept unless the next
 * word is lower-case (dialogue tags, trailing ellipses), the next words form a speech tag with a
 * capitalised speaker ("‘Wait!’ Greta called."), or the candidate is a title abbreviation, a number
 * abbreviation before its numeral ("No. 7", "Mk. IV"), or an initial. Limits: a sentence ending in a title abbreviation is not split, a capitalised name after
 * an ellipsis starts a new sentence, and CJK full stops always split.
 */
public final class SentenceSplitter {
    private static final Set<String> TERMINALS = Set.of(".", "!", "?", "!?", "?!", "。", "！", "？", "‼", "⁇");
    private static final Set<String> CLOSERS = Set.of(")", "]", "}", "!", "?", "」", "』");

    private SentenceSplitter() {
    }

    /** Splits one paragraph's tokens. */
    public static List<Sentence> split(List<Token> tokens, QuoteDetector.Role[] roles) {
        List<Sentence> out = new ArrayList<>();
        int n = tokens.size();
        int sentenceStart = 0;
        int i = 0;
        while (i < n) {
            Token t = tokens.get(i);
            if (!isCandidate(tokens, roles, i)) {
                i++;
                continue;
            }
            int j = i + 1;
            boolean absorbedClose = false;
            while (j < n && (roles[j] == QuoteDetector.Role.CLOSE || CLOSERS.contains(tokens.get(j).text()))) {
                absorbedClose |= roles[j] == QuoteDetector.Role.CLOSE;
                j++;
            }
            if (j >= n) {
                break;
            }
            if (isBoundary(tokens, t, j, absorbedClose)) {
                out.add(sentence(out.size(), tokens, sentenceStart, j));
                sentenceStart = j;
            }
            i = j;
        }
        if (sentenceStart < n) {
            out.add(sentence(out.size(), tokens, sentenceStart, n));
        }
        return out;
    }

    private static boolean isCandidate(List<Token> tokens, QuoteDetector.Role[] roles, int i) {
        Token t = tokens.get(i);
        return switch (t.kind()) {
            case PUNCT -> TERMINALS.contains(t.text());
            case ELLIPSIS -> true;
            case DASH -> i + 1 < tokens.size() && roles[i + 1] == QuoteDetector.Role.CLOSE;
            case ABBREVIATION -> {
                String bare = Lexicon.key(t.text().substring(0, t.text().length() - 1));
                boolean title = Lexicon.TITLE_ABBREVIATIONS.contains(bare)
                        || Lexicon.NUMBER_ABBREVIATIONS.contains(bare);
                boolean initial = t.text().length() == 2 && Character.isUpperCase(t.text().charAt(0));
                yield !title && !initial;
            }
            default -> false;
        };
    }

    private static boolean isBoundary(List<Token> tokens, Token candidate, int next, boolean absorbedClose) {
        Token t = tokens.get(next);
        String c = candidate.text();
        if (c.equals("。") || c.equals("！") || c.equals("？")) {
            return true;
        }
        if (t.isLowerCase()) {
            return false;
        }
        if (absorbedClose && isSpeechTag(tokens, next)) {
            return false;
        }
        if (candidate.kind() == Token.Kind.ELLIPSIS && t.text().equals("I")) {
            return false;
        }
        if (candidate.kind() == Token.Kind.ABBREVIATION) {
            return t.isCapitalised() || t.kind() == Token.Kind.QUOTE;
        }
        return true;
    }

    /** Capitalised name or title words followed by a speech verb ("Greta called", "Mr. Hale said"). */
    static boolean isSpeechTag(List<Token> tokens, int from) {
        int k = from;
        int names = 0;
        while (k < tokens.size() && names < 4) {
            Token t = tokens.get(k);
            if ((t.kind() == Token.Kind.WORD || t.kind() == Token.Kind.ABBREVIATION) && t.isCapitalised()
                    && !Lexicon.PRONOUNS.containsKey(t.key()) && !Lexicon.COMMON_CAPITALISED.contains(t.key())
                    || (t.kind() == Token.Kind.ABBREVIATION && Lexicon.TITLES.containsKey(t.key()))) {
                names++;
                k++;
                continue;
            }
            break;
        }
        if (names == 0 || k >= tokens.size()) {
            return false;
        }
        return Lexicon.SPEECH_VERBS.contains(tokens.get(k).key());
    }

    private static Sentence sentence(int index, List<Token> tokens, int from, int to) {
        return new Sentence(index, tokens.get(from).start(), tokens.get(to - 1).end(), from, to);
    }
}
