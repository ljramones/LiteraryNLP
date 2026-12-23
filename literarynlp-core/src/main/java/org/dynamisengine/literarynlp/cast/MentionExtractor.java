package org.dynamisengine.literarynlp.cast;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.dynamisengine.literarynlp.text.Lexicon;
import org.dynamisengine.literarynlp.text.QuoteDetector;
import org.dynamisengine.literarynlp.text.SegmentedParagraph;
import org.dynamisengine.literarynlp.text.Segmenter;
import org.dynamisengine.literarynlp.text.Sentence;
import org.dynamisengine.literarynlp.text.Token;

/**
 * Finds candidate mentions of people and individual animals: names, titles, descriptions and pronouns.
 *
 * <p>Capitalisation is the main cue for names. A capitalised word that opens a sentence, a quotation
 * or a line is accepted as a name only when the same analysed text also uses it capitalised in the
 * middle of a sentence, when a speech verb or possessive follows it, or when it is neither a common
 * word nor attested in lower case in the analysed text. Places are recognised by place prefixes
 * ("Port", "Mount") or, for single words, by locative contexts without any person cue. Months, days,
 * languages, named days ("Midsummer Eve") and words followed by a number ("Meiji 4") are not names.
 * Every statistic is computed from the analysed book alone, so a prefix is never influenced by its
 * continuation.
 */
public final class MentionExtractor {
    /** Prepositions that cannot follow a sentence-initial name used as a subject. */
    private static final Set<String> INITIAL_PREPOSITIONS = Set.of("in", "at", "to", "from", "toward", "towards",
            "into", "onto", "near", "beyond", "through", "across", "outside", "inside", "past", "via", "around", "over",
            "of", "before", "after", "under", "beneath", "below", "above", "behind", "beside", "between", "among",
            "against", "along", "within", "without", "upon", "with", "during", "until", "since", "by", "for");
    /** Subject pronouns, which cannot directly follow a name that is itself the subject. */
    private static final Set<String> SUBJECT_PRONOUNS = Set.of("i", "you", "he", "she", "it", "we", "they");
    private static final Set<String> COPULAS = Set.of("was", "were", "is", "are", "be", "been", "being", "became",
            "become", "becomes", "seemed", "seems", "remained", "'s");
    private static final Set<String> TRAVEL_CUES = Set.of("reached", "reach", "reaches", "left", "leave", "leaves",
            "entered", "visited", "leaving", "reaching", "approached", "toward", "towards");
    private static final Set<String> COMMUNICATION = Set.of("wrote", "write", "writes", "said", "spoke", "whispered",
            "told", "sent", "called", "shouted", "cried", "murmured", "talked", "explained", "replied", "letter");
    private static final Set<String> FUNCTION_AFTER = Set.of("of", "in", "at", "to", "from", "with", "for", "on", "by",
            "and", "or", "the", "a", "an", "nor", "but");

    private MentionExtractor() {
    }

    /** Extracts mentions from a segmented book, in reading order. */
    public static List<Mention> extract(Segmenter.SegmentedBook book) {
        Stats stats = Stats.collect(book);
        List<Mention> out = new ArrayList<>();
        for (SegmentedParagraph p : book.paragraphs()) {
            extractParagraph(p, stats, out);
        }
        out.sort(Comparator.comparingInt(Mention::paragraphIndex).thenComparingInt(Mention::start)
                .thenComparingInt(Mention::end));
        return out;
    }

    // ------------------------------------------------------------------ statistics over the analysed text

    private static final class Stats {
        final Set<String> midSentenceForms = new HashSet<>();
        final Set<String> midSentenceWords = new HashSet<>();
        final Set<String> lowercaseWords = new HashSet<>();
        final Map<String, Integer> placeCues = new HashMap<>();
        final Map<String, Integer> personCues = new HashMap<>();

        static Stats collect(Segmenter.SegmentedBook book) {
            Stats s = new Stats();
            for (SegmentedParagraph p : book.paragraphs()) {
                List<Token> ts = p.tokens();
                boolean[] initial = initialFlags(p);
                for (int i = 0; i < ts.size(); i++) {
                    Token t = ts.get(i);
                    if (t.kind() == Token.Kind.WORD && t.isLowerCase()) {
                        s.lowercaseWords.add(t.key());
                    }
                    if (!isNameWord(t) || initial[i]) {
                        continue;
                    }
                    s.midSentenceWords.add(t.key());
                    int j = i;
                    StringBuilder form = new StringBuilder();
                    while (j < ts.size() && isNameWord(ts.get(j))) {
                        if (form.length() > 0) {
                            form.append(' ');
                        }
                        form.append(ts.get(j).key());
                        s.midSentenceForms.add(form.toString());
                        j++;
                    }
                }
                for (int i = 0; i < ts.size(); i++) {
                    Token t = ts.get(i);
                    if (!isNameWord(t)) {
                        continue;
                    }
                    String key = t.key();
                    if (isPlaceCue(ts, i)) {
                        s.placeCues.merge(key, 1, Integer::sum);
                    }
                    if (isPersonCue(ts, i, initial)) {
                        s.personCues.merge(key, 1, Integer::sum);
                    }
                }
            }
            return s;
        }
    }

    /** A capitalised alphabetic word (not the pronoun I, not CJK). */
    static boolean isNameWord(Token t) {
        if (t.kind() != Token.Kind.WORD || !t.isCapitalised() || t.text().equals("I")) {
            return false;
        }
        return Character.isLetter(t.text().codePointAt(0)) && !isContraction(t.key());
    }

    /** "I'll", "You're", "Don't", "Let's": a word plus a contracted auxiliary or negation. */
    static boolean isContraction(String key) {
        int apostrophe = key.indexOf('\'');
        if (apostrophe <= 0) {
            return false;
        }
        String suffix = key.substring(apostrophe + 1);
        return Set.of("ll", "re", "ve", "d", "m", "s", "t").contains(suffix);
    }

    /** Tokens that open a sentence, a quotation, a line or follow a colon. */
    static boolean[] initialFlags(SegmentedParagraph p) {
        List<Token> ts = p.tokens();
        boolean[] initial = new boolean[ts.size()];
        for (Sentence s : p.sentences()) {
            for (int i = s.tokenStart(); i < s.tokenEnd(); i++) {
                if (ts.get(i).isWordLike()) {
                    initial[i] = true;
                    break;
                }
            }
        }
        for (int i = 1; i < ts.size(); i++) {
            Token prev = ts.get(i - 1);
            Token t = ts.get(i);
            String gap = p.text().substring(prev.end(), t.start());
            if (p.role(i - 1) == QuoteDetector.Role.OPEN || gap.indexOf('\n') >= 0 || prev.text().equals(":")
                    || (prev.kind() == Token.Kind.QUOTE && p.role(i - 1) != QuoteDetector.Role.APOSTROPHE && i == 1)) {
                initial[i] = true;
            }
        }
        return initial;
    }

    private static boolean isPlaceCue(List<Token> ts, int i) {
        if (i == 0) {
            return false;
        }
        String prev = ts.get(i - 1).key();
        if (TRAVEL_CUES.contains(prev)) {
            return true;
        }
        if (!Lexicon.LOCATIVE.contains(prev) || prev.equals("of")) {
            return false;
        }
        if (prev.equals("to") && i >= 2 && COMMUNICATION.contains(ts.get(i - 2).key())) {
            return false;
        }
        return true;
    }

    private static boolean isPersonCue(List<Token> ts, int i, boolean[] initial) {
        Token t = ts.get(i);
        Token prev = i > 0 ? ts.get(i - 1) : null;
        Token next = i + 1 < ts.size() ? ts.get(i + 1) : null;
        if (prev != null && (Lexicon.TITLES.containsKey(prev.key()) || Lexicon.SPEECH_VERBS.contains(prev.key()))) {
            return true;
        }
        if (next != null && (Lexicon.SPEECH_VERBS.contains(next.key()) || next.text().endsWith("s") && next.text().length() == 2
                && (next.text().startsWith("'") || next.text().startsWith("\u2019")))) {
            return true;
        }
        if (next != null && next.kind() == Token.Kind.WORD && next.isLowerCase() && !FUNCTION_AFTER.contains(next.key())
                && !Lexicon.LOCATIVE.contains(next.key()) && (initial[i] || prev == null || prev.text().equals(","))) {
            return true;
        }
        return t.isCapitalised() && next != null && next.text().equals(",") && prev != null && prev.text().equals(",");
    }

    // ------------------------------------------------------------------ extraction

    private static void extractParagraph(SegmentedParagraph p, Stats stats, List<Mention> out) {
        List<Token> ts = p.tokens();
        if (ts.isEmpty()) {
            return;
        }
        boolean[] initial = initialFlags(p);
        boolean[] used = new boolean[ts.size()];
        // Names and titles.
        for (int i = 0; i < ts.size(); i++) {
            if (used[i]) {
                continue;
            }
            int consumed = tryName(p, ts, i, initial, stats, out);
            if (consumed > i) {
                for (int k = i; k < consumed; k++) {
                    used[k] = true;
                }
                i = consumed - 1;
            }
        }
        // Descriptions.
        for (int i = 0; i < ts.size(); i++) {
            tryNominal(p, ts, i, out);
        }
        // Pronouns.
        for (int i = 0; i < ts.size(); i++) {
            Token t = ts.get(i);
            if (t.kind() == Token.Kind.WORD && Lexicon.PRONOUNS.containsKey(t.key())) {
                Lexicon.Gender g = Lexicon.PRONOUNS.get(t.key());
                out.add(mention(p, i, i + 1, Mention.Type.PRONOUN, Mention.Kind.UNKNOWN, g, null, List.of(), null,
                        t.key(), null, initial));
            }
        }
    }

    /** Returns the token index after a name or title mention starting at {@code i}, or {@code i} if none. */
    private static int tryName(SegmentedParagraph p, List<Token> ts, int i, boolean[] initial, Stats stats, List<Mention> out) {
        Token t = ts.get(i);
        boolean titleToken = (t.kind() == Token.Kind.ABBREVIATION || t.kind() == Token.Kind.WORD) && t.isCapitalised()
                && Lexicon.TITLES.containsKey(t.key());
        boolean placePrefix = t.isCapitalised() && Lexicon.PLACE_PREFIXES.contains(t.key());
        if (!titleToken && !isNameWord(t)) {
            return i;
        }
        if (placePrefix && i + 1 < ts.size() && isNameWord(ts.get(i + 1))) {
            int j = i + 1;
            while (j < ts.size() && isNameWord(ts.get(j))) {
                j++;
            }
            return j;
        }
        int nameStart = i;
        String honorific = null;
        if (titleToken && i + 1 < ts.size() && isNameWord(ts.get(i + 1))
                && !Lexicon.COMMON_CAPITALISED.contains(ts.get(i + 1).key())) {
            honorific = t.text();
            nameStart = i + 1;
        } else if (titleToken && t.kind() == Token.Kind.WORD) {
            return tryTitle(p, ts, i, initial, out);
        } else if (titleToken) {
            return i + 1;
        }
        int j = nameStart;
        while (j < ts.size() && isNameWord(ts.get(j))) {
            j++;
        }
        int from = nameStart;
        String modifier = null;
        if (honorific == null && initial[from]) {
            // Drop common sentence-opening words unless the whole sequence is a name seen mid-sentence.
            while (from < j && Lexicon.COMMON_CAPITALISED.contains(ts.get(from).key())
                    && !stats.midSentenceForms.contains(formKey(ts, from, j))) {
                if (Lexicon.DISTINGUISHING_MODIFIERS.contains(ts.get(from).key())) {
                    modifier = ts.get(from).key();
                }
                from++;
            }
            if (from == j) {
                return j;
            }
            if (from == nameStart && j - from == 1 && !acceptInitialSingle(ts, from, stats)) {
                return j;
            }
        } else if (honorific == null) {
            // Mid-sentence: trim trailing common words such as a capitalised "I" never reach here; trim leading ones.
            while (from < j && Lexicon.COMMON_CAPITALISED.contains(ts.get(from).key())
                    && !stats.midSentenceForms.contains(formKey(ts, from, j))) {
                from++;
            }
            if (from == j) {
                return j;
            }
        }
        if (!isPersonCandidate(ts, from, j, honorific != null, stats)) {
            return j;
        }
        if (modifier == null && from > 0) {
            String before = ts.get(from - 1).key();
            if (Lexicon.DISTINGUISHING_MODIFIERS.contains(before) && ts.get(from - 1).isLowerCase()) {
                modifier = before;
            }
        }
        List<String> parts = new ArrayList<>();
        for (int k = from; k < j; k++) {
            parts.add(ts.get(k).text());
        }
        int spanStart = honorific != null ? i : from;
        Lexicon.Gender g = honorific != null ? Lexicon.TITLES.getOrDefault(Lexicon.key(honorific), Lexicon.Gender.UNKNOWN)
                : Lexicon.Gender.UNKNOWN;
        out.add(mention(p, spanStart, j, Mention.Type.PROPER, Mention.Kind.UNKNOWN, g, honorific, parts, modifier,
                null, null, initial));
        return j;
    }

    private static int tryTitle(SegmentedParagraph p, List<Token> ts, int i, boolean[] initial, List<Mention> out) {
        Token t = ts.get(i);
        Token prev = i > 0 ? ts.get(i - 1) : null;
        Lexicon.Gender g = Lexicon.TITLES.getOrDefault(t.key(), Lexicon.Gender.UNKNOWN);
        if (prev != null && prev.key().equals("the")) {
            out.add(mention(p, i - 1, i + 1, Mention.Type.TITLE, Mention.Kind.PERSON, g, null, List.of(t.text()), null,
                    t.key(), null, initial));
            return i + 1;
        }
        boolean determiner = prev != null && Lexicon.DETERMINERS.contains(prev.key());
        if (!determiner && (p.inQuote(i) || !initial[i]) && isKinshipOrTitleName(t.key())) {
            out.add(mention(p, i, i + 1, Mention.Type.TITLE, Mention.Kind.PERSON, g, null, List.of(t.text()), null,
                    t.key(), null, initial));
        }
        return i + 1;
    }

    private static boolean isKinshipOrTitleName(String key) {
        return Set.of("father", "mother", "uncle", "aunt", "auntie", "granny", "grandpa", "grandma", "captain",
                "doctor", "admiral", "master", "mistress", "sir", "madam", "miss", "professor", "colonel", "major",
                "judge", "sister", "brother").contains(key);
    }

    private static boolean acceptInitialSingle(List<Token> ts, int i, Stats stats) {
        Token t = ts.get(i);
        String key = t.key();
        if (stats.midSentenceWords.contains(key)) {
            return true;
        }
        Token next = i + 1 < ts.size() ? ts.get(i + 1) : null;
        if (next != null && (Lexicon.SPEECH_VERBS.contains(next.key()) || next.key().equals("'s"))) {
            return true;
        }
        // A capitalised first word followed by a preposition or a subject pronoun ("Halfway over she...",
        // "Bread before kings") is an adverbial or a noun, not a person acting: a named subject is followed
        // by its verb. Names seen elsewhere mid-sentence were accepted above.
        if (next != null && (INITIAL_PREPOSITIONS.contains(next.key()) || SUBJECT_PRONOUNS.contains(next.key()))) {
            return false;
        }
        // "Nineteen days", "Sixty-nine years", "Eleven-metre swell": a number word, not a name.
        if (isNumberWord(key)) {
            return false;
        }
        // "Play the recording", "Fetch a lamp": a word directly before a determiner opens an imperative.
        if (next != null && Lexicon.DETERMINERS.contains(next.key())) {
            return false;
        }
        if (stats.lowercaseWords.contains(key) || Lexicon.COMMON_CAPITALISED.contains(key)) {
            return false;
        }
        if (key.endsWith("ly") || key.endsWith("ing")) {
            return false;
        }
        return next != null && (next.kind() == Token.Kind.WORD && next.isLowerCase() || next.text().equals(","));
    }

    private static final Set<String> NUMBER_WORDS = Set.of("one", "two", "three", "four", "five", "six", "seven",
            "eight", "nine", "ten", "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen",
            "eighteen", "nineteen", "twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety",
            "hundred", "thousand");

    /** A number word, alone or as the first part of a hyphenated word ("sixty-nine", "eleven-metre"). */
    private static boolean isNumberWord(String key) {
        int dash = key.indexOf('-');
        return NUMBER_WORDS.contains(dash > 0 ? key.substring(0, dash) : key);
    }

    private static boolean isPersonCandidate(List<Token> ts, int from, int to, boolean titled, Stats stats) {
        String first = ts.get(from).key();
        String last = ts.get(to - 1).key();
        if (titled) {
            return true;
        }
        for (int k = from; k < to; k++) {
            String key = ts.get(k).key();
            if (Lexicon.MONTHS.containsKey(key) || Lexicon.DAYS.contains(key) || Lexicon.LANGUAGES.contains(key)) {
                return false;
            }
        }
        if (to - from >= 2 && (last.equals("eve") || last.equals("day"))) {
            return false;
        }
        if (to < ts.size() && ts.get(to).kind() == Token.Kind.NUMBER) {
            return false;
        }
        if (from > 0 && Lexicon.PLACE_PREFIXES.contains(ts.get(from - 1).key())) {
            return false;
        }
        if (from > 0 && (ts.get(from - 1).key().equals("the") || ts.get(from - 1).key().equals("a"))
                && to < ts.size() && ts.get(to).kind() == Token.Kind.WORD && ts.get(to).isLowerCase()) {
            return false;
        }
        if (to - from == 1) {
            int place = stats.placeCues.getOrDefault(first, 0);
            int person = stats.personCues.getOrDefault(first, 0);
            if (place > 0 && person == 0) {
                return false;
            }
        }
        return true;
    }

    private static void tryNominal(SegmentedParagraph p, List<Token> ts, int i, List<Mention> out) {
        Token det = ts.get(i);
        String possessor = null;
        if (det.kind() == Token.Kind.WORD && det.key().equals("'s") && i > 0) {
            Token owner = ts.get(i - 1);
            if (!isNameWord(owner)) {
                return;
            }
            possessor = owner.text();
        } else if (det.kind() != Token.Kind.WORD || !Lexicon.DETERMINERS.contains(det.key())) {
            return;
        } else if (Set.of("my", "his", "her", "your", "our", "their").contains(det.key())) {
            possessor = det.key();
        }
        if (i > 0 && COPULAS.contains(ts.get(i - 1).key()) && possessor == null) {
            return;
        }
        int head = -1;
        int k = i + 1;
        int limit = Math.min(ts.size(), i + 6);
        while (k < limit) {
            Token t = ts.get(k);
            boolean clitic = t.key().equals("'s");
            if (!(t.kind() == Token.Kind.WORD && (t.isLowerCase() || clitic))) {
                break;
            }
            if (!clitic && (Lexicon.PERSON_NOUNS.containsKey(t.key()) || Lexicon.ANIMAL_NOUNS.containsKey(t.key()))) {
                head = k;
                // A possessive head may own the real referent: "the ship's cat".
                if (k + 1 < ts.size() && ts.get(k + 1).key().equals("'s")) {
                    k++;
                    continue;
                }
                break;
            }
            if (Lexicon.DETERMINERS.contains(t.key()) || Lexicon.PRONOUNS.containsKey(t.key())
                    || Lexicon.SPEECH_VERBS.contains(t.key()) || FUNCTION_AFTER.contains(t.key())) {
                break;
            }
            k++;
        }
        if (head < 0) {
            return;
        }
        int start = possessor != null && det.key().equals("'s") ? i - 1 : i;
        String headKey = ts.get(head).key();
        boolean animal = Lexicon.ANIMAL_NOUNS.containsKey(headKey) && !Lexicon.PERSON_NOUNS.containsKey(headKey);
        Lexicon.Gender g = animal ? Lexicon.ANIMAL_NOUNS.get(headKey) : Lexicon.PERSON_NOUNS.get(headKey);
        boolean[] initial = initialFlags(p);
        out.add(mention(p, start, head + 1, Mention.Type.NOMINAL, animal ? Mention.Kind.ANIMAL : Mention.Kind.PERSON,
                g, null, List.of(), null, headKey, possessor, initial));
    }

    private static String formKey(List<Token> ts, int from, int to) {
        StringBuilder b = new StringBuilder();
        for (int k = from; k < to; k++) {
            if (b.length() > 0) {
                b.append(' ');
            }
            b.append(ts.get(k).key());
        }
        return b.toString();
    }

    private static Mention mention(SegmentedParagraph p, int tokenStart, int tokenEnd, Mention.Type type,
                                   Mention.Kind kind, Lexicon.Gender gender, String honorific, List<String> parts,
                                   String modifier, String head, String possessor, boolean[] initial) {
        List<Token> ts = p.tokens();
        int start = ts.get(tokenStart).start();
        int end = ts.get(tokenEnd - 1).end();
        int quote = p.quoteAt(tokenStart);
        int depth = quote < 0 ? 0 : p.quotes().get(quote).depth() + 1;
        Sentence s = p.sentenceOf(tokenStart);
        boolean subject = false;
        if (tokenEnd < ts.size()) {
            Token next = ts.get(tokenEnd);
            subject = next.kind() == Token.Kind.WORD && next.isLowerCase() && !FUNCTION_AFTER.contains(next.key())
                    && !Lexicon.LOCATIVE.contains(next.key());
        }
        String id = "m:" + p.paragraphId() + ":" + start + "-" + end;
        return new Mention(id, p.paragraphId(), p.globalIndex(), s.index(), tokenStart, tokenEnd, start, end,
                p.text().substring(start, end), type, kind, gender, honorific, parts, modifier, head, possessor,
                quote, depth, initial[tokenStart], subject);
    }
}
