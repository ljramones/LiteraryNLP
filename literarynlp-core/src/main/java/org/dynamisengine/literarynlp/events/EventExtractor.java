package org.dynamisengine.literarynlp.events;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.dynamisengine.literarynlp.cast.Cast;
import org.dynamisengine.literarynlp.cast.Mention;
import org.dynamisengine.literarynlp.cast.MentionLink;
import org.dynamisengine.literarynlp.cast.QuoteAttribution;
import org.dynamisengine.literarynlp.source.Book;
import org.dynamisengine.literarynlp.source.Citation;
import org.dynamisengine.literarynlp.source.Citations;
import org.dynamisengine.literarynlp.source.Evidence;
import org.dynamisengine.literarynlp.text.Lexicon;
import org.dynamisengine.literarynlp.text.SegmentedParagraph;
import org.dynamisengine.literarynlp.text.Segmenter;
import org.dynamisengine.literarynlp.text.Sentence;
import org.dynamisengine.literarynlp.text.Token;

/**
 * Finds events with rules over tokens, mentions and quotation attributions.
 *
 * <p>A verb from {@link Verbs} becomes an event unless a determiner shows it is a noun ("the
 * crossing") or "to" marks an infinitive. Its subject is the nearest mention before it in the
 * clause, or the subject of a verb it is coordinated with. Negators between subject and verb, or a
 * negative object ("heard none of it"), make it {@code NEGATIVE}; hedges and modal auxiliaries make
 * it {@code SPECULATIVE}; "will" or "shall" make it {@code FUTURE}; "if" makes it
 * {@code HYPOTHETICAL}. Inside dialogue an event is {@code ASSERTED_BY_CHARACTER} with the speaker as
 * source. In narration a perception verb is {@code WITNESSED}, hearing followed by "that", "of",
 * "about" or "from" is {@code HEARSAY} and the reported clause is {@code REPORTED}, and everything
 * after a memory verb in its sentence is {@code RECOLLECTION}.
 */
public final class EventExtractor {
    private static final Set<String> NEGATIVE_OBJECTS = Set.of("none", "nothing", "nobody", "no-one");
    private static final Set<String> NEGATIVE_SUBJECTS = Set.of("nobody", "nothing", "none", "no-one");
    private static final Set<String> CLAUSE_BREAKS = Set.of(";", ":", "—", "–");
    private static final Set<String> OBJECT_PREPOSITIONS = Set.of("at", "for", "to", "with", "on", "about");
    private static final Set<String> NOUN_DETERMINERS = Set.of("the", "a", "an", "this", "that", "his", "her", "my",
            "your", "our", "their", "its", "every", "each", "some", "no");
    private static final Set<String> STOP_OBJECT = Set.of("on", "in", "at", "to", "from", "with", "by", "for", "of",
            "and", "or", "but", "though", "when", "until", "after", "before", "as", "since", "while", "across",
            "over", "into", "out", "up", "down", "back", "off", "away", "through", "under", "beside", "behind",
            "without", "toward", "towards", "that", "which", "who", "where", "if", "because", "so", "then", "still",
            "too", "again", "once", "last", "first", "every", "all");

    private EventExtractor() {
    }

    /** Extracts events from a segmented book using its cast and time expressions. */
    public static List<Event> extract(Book book, Segmenter.SegmentedBook seg, Cast cast, List<TimeExpression> times) {
        Map<String, List<Mention>> mentionsByParagraph = new HashMap<>();
        for (Mention m : cast.mentions()) {
            mentionsByParagraph.computeIfAbsent(m.paragraphId(), k -> new ArrayList<>()).add(m);
        }
        Map<String, QuoteAttribution> quoteById = new HashMap<>();
        for (QuoteAttribution q : cast.quotes()) {
            quoteById.put(q.content().paragraphId() + ":" + q.content().start(), q);
        }
        Map<String, List<TimeExpression>> timesByParagraph = new HashMap<>();
        for (TimeExpression t : times) {
            timesByParagraph.computeIfAbsent(t.citation().paragraphId(), k -> new ArrayList<>()).add(t);
        }
        List<Event> out = new ArrayList<>();
        for (SegmentedParagraph p : seg.paragraphs()) {
            List<Mention> ms = mentionsByParagraph.getOrDefault(p.paragraphId(), List.of());
            for (Sentence s : p.sentences()) {
                extractSentence(book, p, s, ms, cast, quoteById, timesByParagraph.getOrDefault(p.paragraphId(), List.of()), out);
            }
        }
        return out;
    }

    private static boolean inMention(List<Mention> ms, int token) {
        for (Mention m : ms) {
            if (m.type() != Mention.Type.PRONOUN && token >= m.tokenStart() && token < m.tokenEnd()) {
                return true;
            }
        }
        return false;
    }

    private static boolean isTrigger(SegmentedParagraph p, List<Mention> ms, int i) {
        List<Token> ts = p.tokens();
        Token t = ts.get(i);
        if (t.kind() != Token.Kind.WORD || !t.isLowerCase() || Verbs.lemma(t.key()) == null || inMention(ms, i)) {
            return false;
        }
        if (Set.of("set", "lay", "read", "left", "found", "saw").contains(t.key()) && i > 0
                && NOUN_DETERMINERS.contains(ts.get(i - 1).key())) {
            return false;
        }
        if (i > 0 && NOUN_DETERMINERS.contains(ts.get(i - 1).key())) {
            return false;
        }
        if (i > 0 && ts.get(i - 1).key().equals("to")) {
            return false;
        }
        if (t.key().endsWith("ing") && i > 0 && !Set.of("was", "were", "is", "are", "been", "be").contains(ts.get(i - 1).key())) {
            return false;
        }
        return !(t.key().equals("left") && i + 1 < ts.size() && ts.get(i + 1).key().equals("hand"));
    }

    private static void extractSentence(Book book, SegmentedParagraph p, Sentence s, List<Mention> ms, Cast cast,
                                        Map<String, QuoteAttribution> quoteById, List<TimeExpression> times,
                                        List<Event> out) {
        List<Token> ts = p.tokens();
        Citation sentence = Citations.of(book, p.paragraphId(), s.start(), s.end());
        Mention lastSubject = null;
        boolean lastSubjectNegative = false;
        int lastVerb = -1;
        int recollectionFrom = Integer.MAX_VALUE;
        String recollector = null;
        int reportFrom = Integer.MAX_VALUE;
        String reportSource = null;
        int speculativeFrom = Integer.MAX_VALUE;
        String believer = null;
        List<Integer> triggers = new ArrayList<>();
        for (int i = s.tokenStart(); i < s.tokenEnd(); i++) {
            if (isTrigger(p, ms, i)) {
                triggers.add(i);
            }
        }
        for (int ti = 0; ti < triggers.size(); ti++) {
            int v = triggers.get(ti);
            String lemma = Verbs.lemma(ts.get(v).key());
            int quote = p.quoteAt(v);
            // Subject: nearest mention before the verb in the clause, else the coordinated verb's subject.
            Mention subject = null;
            boolean subjectNegative = false;
            int clauseStart = clauseStart(p, s, v, lastVerb);
            // Walk back over auxiliaries and adverbs to what stands before the verb.
            int k0 = v - 1;
            while (k0 >= clauseStart && (Verbs.AUXILIARIES.contains(ts.get(k0).key()) || ts.get(k0).key().endsWith("ly")
                    && ts.get(k0).isLowerCase())) {
                k0--;
            }
            Mention before = k0 >= clauseStart ? mentionEndingAt(ms, k0 + 1) : null;
            String beforeKey = k0 >= clauseStart ? ts.get(k0).key() : "";
            if (before != null && p.quoteAt(before.tokenStart()) == quote) {
                subject = isAppositionTail(p, before, ms) ? appositionHead(p, before, ms) : before;
            } else if (beforeKey.equals(",") && k0 - 1 >= clauseStart && mentionEndingAt(ms, k0) != null) {
                Mention tail = mentionEndingAt(ms, k0);
                subject = isAppositionTail(p, tail, ms) ? appositionHead(p, tail, ms) : tail;
            } else if (beforeKey.equals("and") || beforeKey.equals("or") || beforeKey.equals("but")
                    || beforeKey.equals("then")) {
                if (lastVerb >= 0 && p.quoteAt(lastVerb) == quote) {
                    subject = lastSubject;
                    subjectNegative = lastSubjectNegative;
                } else {
                    for (Mention m : ms) {
                        if (m.tokenStart() >= clauseStart && m.tokenEnd() <= k0 && p.quoteAt(m.tokenStart()) == quote) {
                            subject = m;
                            break;
                        }
                    }
                }
            }
            for (int k = clauseStart; k < v; k++) {
                if (NEGATIVE_SUBJECTS.contains(ts.get(k).key()) && p.quoteAt(k) == quote) {
                    subjectNegative = true;
                    subject = null;
                }
            }
            // Polarity.
            List<Evidence> ev = new ArrayList<>();
            Event.Polarity polarity = Event.Polarity.POSITIVE;
            int from = subject != null ? subject.tokenEnd() : Math.max(clauseStart, lastVerb + 1);
            for (int k = from; k < v; k++) {
                String key = ts.get(k).key();
                if (key.equals("not") || key.equals("never") || key.endsWith("n't")) {
                    polarity = Event.Polarity.NEGATIVE;
                    ev.add(Evidence.supports("NEGATION", "'" + ts.get(k).text() + "' negates '" + ts.get(v).text() + "'",
                            tokens(book, p, k, v + 1)));
                }
            }
            if (v + 1 < s.tokenEnd() && NEGATIVE_OBJECTS.contains(ts.get(v + 1).key())) {
                polarity = Event.Polarity.NEGATIVE;
                ev.add(Evidence.supports("NEGATIVE_OBJECT", "'" + ts.get(v).text() + " " + ts.get(v + 1).text()
                        + "' says it did not happen", tokens(book, p, v, v + 2)));
            }
            if (subjectNegative) {
                polarity = Event.Polarity.NEGATIVE;
                ev.add(Evidence.supports("NEGATIVE_SUBJECT", "no one did it", tokens(book, p, clauseStart, v + 1)));
            }
            // Modality.
            Event.Modality modality = Event.Modality.ACTUAL;
            int scopeStart = subject != null ? Math.min(subject.tokenStart(), from) : from;
            for (int k = s.tokenStart(); k < v; k++) {
                String key = ts.get(k).key();
                boolean inScope = k >= clauseStart || k < scopeStart && isSentenceAdverbial(ts, s, k);
                if (!inScope || p.quoteAt(k) != quote) {
                    continue;
                }
                if (Lexicon.HEDGES.contains(key)) {
                    modality = Event.Modality.SPECULATIVE;
                    ev.add(Evidence.supports("HEDGE", "'" + ts.get(k).text() + "' hedges the statement", tokens(book, p, k, v + 1)));
                } else if (k >= from && Verbs.SPECULATIVE_MODALS.contains(key) && (key.equals("might") || key.equals("may")
                        || k + 1 < v && ts.get(k + 1).key().equals("have"))) {
                    modality = Event.Modality.SPECULATIVE;
                    ev.add(Evidence.supports("MODAL", "'" + ts.get(k).text() + "' marks possibility", tokens(book, p, k, v + 1)));
                } else if (k >= from && (Verbs.FUTURE.contains(key) || key.endsWith("'ll") || key.equals("won't"))
                        && modality == Event.Modality.ACTUAL) {
                    modality = Event.Modality.FUTURE;
                    ev.add(Evidence.supports("FUTURE", "'" + ts.get(k).text() + "' marks the future", tokens(book, p, k, v + 1)));
                } else if (key.equals("if") && modality == Event.Modality.ACTUAL) {
                    modality = Event.Modality.HYPOTHETICAL;
                    ev.add(Evidence.supports("CONDITION", "'if' makes it conditional", tokens(book, p, k, v + 1)));
                }
            }
            if (subject != null && subject.type() == Mention.Type.PRONOUN && subject.text().endsWith("ll")
                    || v > 0 && ts.get(v - 1).key().endsWith("'ll")) {
                if (modality == Event.Modality.ACTUAL) {
                    modality = Event.Modality.FUTURE;
                }
            }
            if (v >= speculativeFrom && modality == Event.Modality.ACTUAL) {
                modality = Event.Modality.SPECULATIVE;
            }
            // Stance and source.
            Event.Stance stance;
            String source;
            String experiencer = null;
            String subjectEntity = entityOf(cast, subject);
            if (quote >= 0) {
                stance = Event.Stance.ASSERTED_BY_CHARACTER;
                QuoteAttribution qa = quoteById.get(p.paragraphId() + ":" + p.quotes().get(quote).contentStart());
                source = qa != null && qa.speaker() != null ? qa.speaker() : "UNKNOWN";
                if (qa != null) {
                    ev.add(Evidence.supports("IN_DIALOGUE", "said in dialogue, not stated by the narrator", qa.content()));
                }
            } else if (v >= reportFrom) {
                stance = Event.Stance.REPORTED;
                source = reportSource != null ? reportSource : "UNKNOWN";
                ev.add(Evidence.supports("REPORTED_CLAUSE", "part of what was heard or told", sentence));
            } else if (v >= recollectionFrom) {
                stance = Event.Stance.RECOLLECTION;
                source = "NARRATOR";
                experiencer = recollector;
                ev.add(Evidence.supports("RECOLLECTION", "inside a memory", sentence));
            } else if (Verbs.HEARING.contains(lemma) && isHearsay(ts, v, s)) {
                stance = Event.Stance.HEARSAY;
                source = "NARRATOR";
                experiencer = subjectEntity;
                ev.add(Evidence.supports("HEARSAY", "'" + ts.get(v).text() + "' introduces a report",
                        tokens(book, p, v, Math.min(s.tokenEnd(), v + 3))));
            } else if (Verbs.MEMORY.contains(lemma)) {
                stance = Event.Stance.RECOLLECTION;
                source = "NARRATOR";
                experiencer = subjectEntity;
                ev.add(Evidence.supports("RECOLLECTION", "'" + ts.get(v).text() + "' opens a memory", tokens(book, p, v, v + 1)));
            } else if (Verbs.PERCEPTION.contains(lemma)) {
                stance = Event.Stance.WITNESSED;
                source = "NARRATOR";
                experiencer = subjectEntity;
                ev.add(Evidence.supports("PERCEPTION", "'" + ts.get(v).text() + "' is direct perception", tokens(book, p, v, v + 1)));
            } else {
                stance = Event.Stance.NARRATED;
                source = "NARRATOR";
            }
            // Object.
            String object = null;
            String objectText = null;
            int o = v + 1;
            if (o < s.tokenEnd() && (OBJECT_PREPOSITIONS.contains(ts.get(o).key()) && !Verbs.HEARING.contains(lemma)
                    || Verbs.DEPART.contains(lemma) && ts.get(o).key().equals("from")
                    || Verbs.ARRIVE.contains(lemma) && ts.get(o).key().equals("in"))) {
                // "sailed from Port Senna", "arrived in Kell": the place is the travel object.
                o++;
            }
            Mention om = mentionAt(ms, o);
            if (om != null && p.quoteAt(o) == quote) {
                object = entityOf(cast, om);
                objectText = om.text();
            } else if (o < s.tokenEnd() && p.quoteAt(o) == quote) {
                int end = o;
                while (end < s.tokenEnd() && end - o < 6) {
                    Token t = ts.get(end);
                    if (t.kind() != Token.Kind.WORD && t.kind() != Token.Kind.NUMBER || STOP_OBJECT.contains(t.key())
                            || end > o && Verbs.lemma(t.key()) != null && !t.key().endsWith("ed")
                            || Verbs.lemma(t.key()) != null && end == o) {
                        break;
                    }
                    end++;
                }
                if (end > o) {
                    objectText = p.text().substring(ts.get(o).start(), ts.get(end - 1).end());
                }
            }
            // Time.
            TimeExpression time = null;
            int nextVerb = ti + 1 < triggers.size() ? triggers.get(ti + 1) : s.tokenEnd();
            for (TimeExpression t : times) {
                int tStart = p.tokenStartingAt(t.citation().start());
                if (t.sentenceIndex() == s.index() && tStart > v && tStart < nextVerb && t.kind() != TimeExpression.Kind.DURATION) {
                    time = t;
                    break;
                }
            }
            if (time == null) {
                for (TimeExpression t : times) {
                    int tStart = p.tokenStartingAt(t.citation().start());
                    if (t.sentenceIndex() == s.index() && tStart < v && tStart >= s.tokenStart()
                            && (subject == null || tStart < subject.tokenStart())
                            && (t.kind() == TimeExpression.Kind.RELATIVE || fronted(ts, s, tStart, t))) {
                        time = t;
                    }
                }
            }
            List<String> candidates = List.of();
            if (subject != null) {
                MentionLink l = cast.links().get(subject.id());
                if (l != null && l.status() == MentionLink.Status.AMBIGUOUS) {
                    candidates = l.candidateIds();
                }
            }
            Citation trigger = tokens(book, p, v, v + 1);
            out.add(new Event("ev:" + p.paragraphId() + ":" + trigger.start() + "-" + trigger.end(), trigger, lemma,
                    subjectEntity, subject != null ? subject.text() : null, candidates, object, objectText, polarity,
                    modality, stance, source, experiencer, time, sentence, ev));
            // Scopes opened by this verb.
            if (quote < 0 && Verbs.MEMORY.contains(lemma) && recollectionFrom == Integer.MAX_VALUE) {
                recollectionFrom = v + 1;
                recollector = subjectEntity;
            }
            if (quote < 0 && Verbs.HEARING.contains(lemma) && isHearsay(ts, v, s)) {
                reportFrom = v + 1;
                reportSource = fromSource(cast, ms, ts, v, s);
            }
            if (quote < 0 && Verbs.REPORT.contains(lemma) && !Verbs.HEARING.contains(lemma) && hasThat(ts, v, s)) {
                reportFrom = v + 1;
                reportSource = subjectEntity;
            }
            if (Verbs.BELIEF.contains(lemma)) {
                speculativeFrom = v + 1;
                believer = subjectEntity;
            }
            lastSubject = subject;
            lastSubjectNegative = subjectNegative;
            lastVerb = v;
        }
    }

    private static boolean isSentenceAdverbial(List<Token> ts, Sentence s, int k) {
        return k == s.tokenStart() || k == s.tokenStart() + 1 && ts.get(s.tokenStart()).kind() == Token.Kind.QUOTE;
    }

    private static int clauseStart(SegmentedParagraph p, Sentence s, int v, int lastVerb) {
        List<Token> ts = p.tokens();
        int start = s.tokenStart();
        for (int k = v - 1; k > s.tokenStart(); k--) {
            String key = ts.get(k).key();
            if (CLAUSE_BREAKS.contains(key) || p.quoteAt(k) != p.quoteAt(v)) {
                start = k + 1;
                break;
            }
            if (Set.of("that", "when", "though", "although", "because", "while", "whereas", "until", "till", "before",
                    "after", "since", "as", "if", "where", "who", "which", "whom").contains(key) && k > lastVerb) {
                start = k + 1;
                break;
            }
        }
        return start;
    }


    private static boolean isAppositionTail(SegmentedParagraph p, Mention m, List<Mention> ms) {
        return m.type() == Mention.Type.NOMINAL && m.tokenStart() >= 2 && p.tokens().get(m.tokenStart() - 1).text().equals(",")
                && appositionHead(p, m, ms) != null;
    }

    private static Mention appositionHead(SegmentedParagraph p, Mention tail, List<Mention> ms) {
        for (Mention m : ms) {
            if (m.type() == Mention.Type.PROPER && m.tokenEnd() == tail.tokenStart() - 1) {
                return m;
            }
        }
        return tail;
    }

    private static boolean isHearsay(List<Token> ts, int v, Sentence s) {
        for (int k = v + 1; k < Math.min(s.tokenEnd(), v + 8); k++) {
            String key = ts.get(k).key();
            if (key.equals("that") || key.equals("of") && k == v + 1 || key.equals("about") && k == v + 1
                    || key.equals("from") && k == v + 1) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasThat(List<Token> ts, int v, Sentence s) {
        for (int k = v + 1; k < Math.min(s.tokenEnd(), v + 4); k++) {
            if (ts.get(k).key().equals("that")) {
                return true;
            }
        }
        return false;
    }

    private static String fromSource(Cast cast, List<Mention> ms, List<Token> ts, int v, Sentence s) {
        for (int k = v + 1; k < Math.min(s.tokenEnd(), v + 3); k++) {
            if (ts.get(k).key().equals("from")) {
                Mention m = mentionAt(ms, k + 1);
                return m != null ? entityOf(cast, m) : null;
            }
        }
        return null;
    }

    private static Mention mentionEndingAt(List<Mention> ms, int tokenEnd) {
        Mention best = null;
        for (Mention m : ms) {
            if (m.tokenEnd() == tokenEnd && (best == null || m.tokenEnd() - m.tokenStart() > best.tokenEnd() - best.tokenStart())) {
                best = m;
            }
        }
        return best;
    }

    /**
     * A date that opens the sentence ("On 10 June 1868, Ines sailed …"), alone or after one preposition, dates
     * the clause it opens.
     */
    private static boolean fronted(List<Token> ts, Sentence s, int tStart, TimeExpression t) {
        if (t.kind() == TimeExpression.Kind.DURATION) {
            return false;
        }
        return tStart == s.tokenStart() || tStart == s.tokenStart() + 1
                && Set.of("on", "in", "by", "at").contains(ts.get(s.tokenStart()).key());
    }

    private static Mention mentionAt(List<Mention> ms, int token) {
        Mention best = null;
        for (Mention m : ms) {
            if (m.tokenStart() == token && (best == null || m.type().ordinal() < best.type().ordinal())) {
                best = m;
            }
        }
        return best;
    }

    private static String entityOf(Cast cast, Mention m) {
        if (m == null) {
            return null;
        }
        MentionLink l = cast.links().get(m.id());
        return l != null && l.status() == MentionLink.Status.LINKED ? l.entityId() : null;
    }

    private static Citation tokens(Book book, SegmentedParagraph p, int from, int to) {
        return Citations.of(book, p.paragraphId(), p.tokens().get(from).start(), p.tokens().get(to - 1).end());
    }
}
