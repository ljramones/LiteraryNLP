package org.dynamisengine.literarynlp.cast;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.dynamisengine.literarynlp.source.Book;
import org.dynamisengine.literarynlp.source.Citation;
import org.dynamisengine.literarynlp.source.Citations;
import org.dynamisengine.literarynlp.source.Evidence;
import org.dynamisengine.literarynlp.text.Lexicon;
import org.dynamisengine.literarynlp.text.QuoteDetector;
import org.dynamisengine.literarynlp.text.QuoteSpan;
import org.dynamisengine.literarynlp.text.SegmentedParagraph;
import org.dynamisengine.literarynlp.text.Segmenter;
import org.dynamisengine.literarynlp.text.Sentence;
import org.dynamisengine.literarynlp.text.Token;

/**
 * Builds the cast of an analysed text: who appears, which mentions refer to whom, who spoke each
 * quotation, who could have heard it, and which identities are open questions.
 *
 * <p>In {@link Mode#CAUTIOUS} mode (the default) names are grouped incrementally in reading order,
 * so a mention's link depends only on what precedes it. A mention with two or more compatible
 * candidates stays {@code AMBIGUOUS}; distinct entities are never merged, only proposed. In
 * {@link Mode#BOOKNLP_FAITHFUL} mode names are grouped by the port of BookNLP's name clustering
 * ({@link BookNlpNameClusterer}), identical descriptions are merged book-wide as BookNLP's
 * {@code cluster_noms} does, and pronouns take the most recent compatible candidate; it exists
 * to measure what the cautious choices cost and save.
 */
public final class CastAnalyzer {

    /** Analysis modes. */
    public enum Mode {
        /** Abstain when two or more candidates remain. */
        CAUTIOUS,
        /** Force a choice where BookNLP would, for comparison. */
        BOOKNLP_FAITHFUL
    }

    private static final Set<String> EPITHETS = Set.of("young", "old", "little", "elder", "younger", "older", "big",
            "small", "junior", "senior");
    private static final Set<String> OTHER = Set.of("other", "another", "second");
    private static final Set<String> COPULA = Set.of("was", "is", "were", "are");
    private static final Set<String> NAMING_VERBS = Set.of("calls", "called", "call", "named", "name", "names");
    private static final Set<String> WRITING_VERBS = Set.of("wrote", "writes", "write", "scrawled", "scribbled",
            "printed", "inscribed", "signed");
    private static final Set<String> ADDRESS_VERBS = Set.of("told", "tells", "tell", "asked", "asks", "answered",
            "promised", "warned", "begged", "reminded", "assured", "informed", "urged", "ordered", "thanked");
    private static final Set<String> OBJECT_PARTICLES = Set.of("out", "up", "down", "away", "back", "off", "over",
            "across", "to", "in", "into", "from", "with", "by", "at", "on", "for", "and", "or", "but", "of", "as",
            "through", "toward", "towards", "home", "again", "too", "once", "alone", "go", "a", "the");
    private static final Set<String> THIRD_SINGULAR = Set.of("he", "him", "his", "himself", "she", "her", "hers", "herself");
    private static final Set<String> SUBJECT_PRONOUNS = Set.of("he", "she");
    private static final Set<String> DEFINITE = Set.of("the", "this", "that");
    private static final Set<String> INDEFINITE = Set.of("a", "an", "another", "one", "some");
    /**
     * Titles that address a family name rather than one person: "Mr. Lind" and "Mrs. Lind" may be any
     * Lind, so an entity known only by such a title and surname never absorbs a new given name.
     */
    private static final Set<String> FAMILY_TITLES = Set.of("mr", "mrs", "ms", "miss", "mx", "mister", "missus",
            "madam", "madame", "mme", "mlle", "monsieur", "mademoiselle", "herr", "frau", "fräulein", "señor",
            "señora", "señorita", "signor", "signora", "signorina");
    private static final Set<String> KINSHIP_TITLES = Set.of("father", "mother", "uncle", "aunt", "auntie", "granny",
            "grandpa", "grandma", "brother", "sister");

    private CastAnalyzer() {
    }

    /** Analyses a book in cautious mode. */
    public static Cast analyze(Book book, Segmenter.SegmentedBook segmented) {
        return analyze(book, segmented, Mode.CAUTIOUS);
    }

    /** Analyses a book in the given mode. */
    public static Cast analyze(Book book, Segmenter.SegmentedBook segmented, Mode mode) {
        if (mode != Mode.CAUTIOUS) {
            return new Run(book, segmented, mode, Map.of()).run();
        }
        // A name extension ("Rui" -> "Rui Okada") is undone when pronouns contradict it: the short form is
        // "she" and the long form "he", or the reverse. The cast is read again with that extension blocked,
        // so the long form becomes its own character with a cited proposal, and later short forms abstain.
        Map<String, List<Evidence>> blocked = new LinkedHashMap<>();
        for (int round = 0; round < 4; round++) {
            Run r = new Run(book, segmented, mode, blocked);
            Cast c = r.run();
            Map<String, List<Evidence>> more = r.genderConflicts();
            more.keySet().removeAll(blocked.keySet());
            if (more.isEmpty()) {
                return c;
            }
            blocked.putAll(more);
        }
        return new Run(book, segmented, mode, blocked).run();
    }

    // ---------------------------------------------------------------------------------------- state

    private record GenderCue(Lexicon.Gender gender, Evidence evidence, long pos) {
    }

    private static final class Ent {
        final String id;
        final CastEntity.Origin origin;
        Mention.Kind kind;
        final Mention first;
        final List<String> mentionIds = new ArrayList<>();
        final LinkedHashSet<String> names = new LinkedHashSet<>();
        final Set<String> nameTokens = new LinkedHashSet<>();
        final Set<String> heads = new HashSet<>();
        final List<GenderCue> cues = new ArrayList<>();
        String epithet;
        /** Known so far only as family title + surname, e.g. "Mr. Lind". */
        boolean familySurnameOnly;
        String relation;
        String relatedTo;
        String label;
        long lastPos;
        /** longestName() state: mentionIds is append-only, so only newly attached mentions are scanned. */
        int namesScanned;
        String longest;
        int longestParts = -1;

        Ent(String id, CastEntity.Origin origin, Mention.Kind kind, Mention first) {
            this.id = id;
            this.origin = origin;
            this.kind = kind;
            this.first = first;
        }

        boolean isNamed() {
            return origin == CastEntity.Origin.NAMED || origin == CastEntity.Origin.EPITHET;
        }
    }

    private static final class ProposalDraft {
        final String a;
        final String b;
        IdentityProposal.Polarity polarity;
        IdentityProposal.Basis basis;
        final List<Evidence> evidence = new ArrayList<>();

        ProposalDraft(String a, String b, IdentityProposal.Polarity polarity, IdentityProposal.Basis basis) {
            this.a = a;
            this.b = b;
            this.polarity = polarity;
            this.basis = basis;
        }
    }

    private record Attribution(MentionLink.Status status, String speaker, String basis, boolean inferred,
                               List<String> candidates, List<Evidence> evidence, List<String> addressees,
                               String addresseeBasis, QuoteAttribution.Mode mode) {
    }

    private static final class Run {
        final Book book;
        final Segmenter.SegmentedBook seg;
        final Mode mode;
        final List<Mention> mentions;
        final Map<String, Mention> byId = new HashMap<>();
        final Map<String, List<Mention>> byParagraph = new HashMap<>();
        final Map<String, SegmentedParagraph> paragraphs;
        final List<SegmentedParagraph> order;
        final Map<String, Integer> chapterOf = new HashMap<>();
        final Map<String, Ent> entities = new LinkedHashMap<>();
        final Map<String, MentionLink> links = new HashMap<>();
        final Map<String, List<GenderCue>> cuesByMention = new HashMap<>();
        final Map<String, Ent> relational = new HashMap<>();
        final Map<String, String> lastIndefinite = new HashMap<>();
        final Map<String, Integer> lastIndefiniteParagraph = new HashMap<>();
        final Map<String, Attribution> attributions = new LinkedHashMap<>();
        final Map<String, ProposalDraft> proposals = new LinkedHashMap<>();
        final List<Mention> deferredRelational = new ArrayList<>();

        /** Name extensions not to make, keyed "mentionId|entityId", with the pronouns that contradict them. */
        final Map<String, List<Evidence>> blocked;
        /** For pronouns linked by a sole-person rule: the mention they refer back to. */
        final Map<String, Mention> antecedent = new LinkedHashMap<>();

        Run(Book book, Segmenter.SegmentedBook seg, Mode mode, Map<String, List<Evidence>> blocked) {
            this.blocked = blocked;
            this.book = book;
            this.seg = seg;
            this.mode = mode;
            this.mentions = MentionExtractor.extract(seg);
            this.paragraphs = seg.byId();
            this.order = seg.paragraphs();
            for (Mention m : mentions) {
                byId.put(m.id(), m);
                byParagraph.computeIfAbsent(m.paragraphId(), k -> new ArrayList<>()).add(m);
            }
            for (SegmentedParagraph p : order) {
                chapterOf.put(p.paragraphId(), book.location(p.paragraphId()).orElseThrow().chapterIndex());
            }
        }

        Cast run() {
            collectGenderCues();
            if (mode == Mode.BOOKNLP_FAITHFUL) {
                faithfulNames();
            } else {
                for (Mention m : mentions) {
                    if (m.type() == Mention.Type.PROPER) {
                        linkName(m);
                    }
                }
            }
            for (Mention m : mentions) {
                if (m.type() == Mention.Type.NOMINAL || m.type() == Mention.Type.TITLE) {
                    linkNominal(m);
                }
            }
            for (Mention m : mentions) {
                if (m.type() == Mention.Type.PRONOUN && !m.inQuote()) {
                    linkPronoun(m, null);
                }
            }
            attributeTopLevelQuotes();
            for (Mention m : mentions) {
                if (m.type() == Mention.Type.PRONOUN && m.inQuote() && THIRD_SINGULAR.contains(m.head())) {
                    linkPronoun(m, attributions.get(quoteId(m.paragraphId(), m.quoteIndex())));
                }
            }
            attributeNestedQuotes();
            for (Mention m : mentions) {
                if (m.type() == Mention.Type.PRONOUN && m.inQuote() && !THIRD_SINGULAR.contains(m.head())) {
                    linkQuotePerson(m);
                }
            }
            for (Mention m : deferredRelational) {
                linkRelational(m);
            }
            for (Mention m : mentions) {
                links.putIfAbsent(m.id(), MentionLink.unresolved(m.id(), unresolvedBasis(m)));
            }
            proposeAssertedIdentities();
            proposeRelationalIdentities();
            return build();
        }

        // ------------------------------------------------------------------------------- helpers

        static long pos(Mention m) {
            return m.paragraphIndex() * 1_000_000L + m.start();
        }

        Citation cite(Mention m) {
            return Citations.of(book, m.paragraphId(), m.start(), m.end());
        }

        Citation citeSentence(SegmentedParagraph p, Sentence s) {
            return Citations.of(book, p.paragraphId(), s.start(), s.end());
        }

        Citation citeTokens(SegmentedParagraph p, int from, int to) {
            return Citations.of(book, p.paragraphId(), p.tokens().get(from).start(), p.tokens().get(to - 1).end());
        }

        Ent newEntity(Mention m, CastEntity.Origin origin, Mention.Kind kind) {
            String id = "e:" + m.paragraphId() + ":" + m.start() + "-" + m.end();
            Ent e = new Ent(id, origin, kind, m);
            entities.put(id, e);
            return e;
        }

        void attach(Mention m, Ent e, String basis, List<Evidence> evidence) {
            e.mentionIds.add(m.id());
            e.lastPos = Math.max(e.lastPos, pos(m));
            if (m.type() == Mention.Type.PROPER) {
                e.names.add(m.form());
            }
            if (m.kind() != Mention.Kind.UNKNOWN && e.kind == Mention.Kind.UNKNOWN) {
                e.kind = m.kind();
            }
            e.cues.addAll(cuesByMention.getOrDefault(m.id(), List.of()));
            links.put(m.id(), MentionLink.linked(m.id(), e.id, basis, evidence));
        }

        /**
         * The form of address a printed title spells, or null for ranks, offices and other titles (which can
         * name the same holder). Spelling variants share a form; no gender is attached to any of them.
         */
        static String courtesyForm(String honorific) {
            if (honorific == null) {
                return null;
            }
            String k = Lexicon.key(honorific);
            k = k.endsWith(".") ? k.substring(0, k.length() - 1) : k;
            return switch (k) {
                case "mr", "mister" -> "mr";
                case "mrs", "missus" -> "mrs";
                case "ms" -> "ms";
                case "miss" -> "miss";
                case "mx" -> "mx";
                case "madam", "madame", "mme" -> "madame";
                case "mademoiselle", "mlle" -> "mademoiselle";
                case "monsieur" -> "monsieur";
                case "herr" -> "herr";
                case "frau" -> "frau";
                case "señor", "senor" -> "senor";
                case "señora", "senora" -> "senora";
                case "signor" -> "signor";
                case "signora" -> "signora";
                default -> null;
            };
        }

        Lexicon.Gender genderAt(Ent e, long pos) {
            boolean male = false;
            boolean female = false;
            for (GenderCue c : e.cues) {
                if (c.pos() <= pos) {
                    male |= c.gender() == Lexicon.Gender.MALE;
                    female |= c.gender() == Lexicon.Gender.FEMALE;
                }
            }
            if (male == female) {
                return Lexicon.Gender.UNKNOWN;
            }
            return male ? Lexicon.Gender.MALE : Lexicon.Gender.FEMALE;
        }

        static boolean compatible(Lexicon.Gender entity, Lexicon.Gender wanted) {
            if (wanted != Lexicon.Gender.MALE && wanted != Lexicon.Gender.FEMALE) {
                return true;
            }
            return entity == Lexicon.Gender.UNKNOWN || entity == wanted;
        }

        Ent linkedEntity(Mention m) {
            MentionLink l = links.get(m.id());
            return l != null && l.status() == MentionLink.Status.LINKED ? entities.get(l.entityId()) : null;
        }

        List<Mention> mentionsIn(String paragraphId) {
            return byParagraph.getOrDefault(paragraphId, List.of());
        }

        /** The mention starting at a token: a name before a description, a description before a pronoun. */
        Mention mentionStartingAt(SegmentedParagraph p, int token, boolean pronounsToo) {
            Mention best = null;
            for (Mention m : mentionsIn(p.paragraphId())) {
                if (m.tokenStart() != token || !pronounsToo && m.type() == Mention.Type.PRONOUN) {
                    continue;
                }
                if (best == null || m.type().ordinal() < best.type().ordinal()) {
                    best = m;
                }
            }
            return best;
        }

        Mention mentionEndingAt(SegmentedParagraph p, int tokenEnd, Mention.Type type) {
            for (Mention m : mentionsIn(p.paragraphId())) {
                if (m.tokenEnd() == tokenEnd && (type == null || m.type() == type)) {
                    return m;
                }
            }
            return null;
        }

        static String quoteId(String paragraphId, int quoteIndex) {
            return "q:" + paragraphId + ":" + quoteIndex;
        }

        String unresolvedBasis(Mention m) {
            if (m.type() == Mention.Type.PRONOUN) {
                if (Lexicon.FIRST_PERSON.contains(m.head())) {
                    return m.inQuote() ? "SPEAKER_UNKNOWN" : "FIRST_PERSON_NARRATOR";
                }
                if (Lexicon.SECOND_PERSON.contains(m.head())) {
                    return "ADDRESSEE_UNKNOWN";
                }
                if (Lexicon.PRONOUNS.get(m.head()) == Lexicon.Gender.PLURAL) {
                    return "PLURAL_NOT_RESOLVED";
                }
            }
            return "NO_CANDIDATE";
        }

        // ---------------------------------------------------------------------------- gender cues

        void cue(Mention target, Lexicon.Gender g, String rule, String note, Citation where, long pos) {
            if (g != Lexicon.Gender.MALE && g != Lexicon.Gender.FEMALE) {
                return;
            }
            cuesByMention.computeIfAbsent(target.id(), k -> new ArrayList<>())
                    .add(new GenderCue(g, Evidence.supports(rule, note, where), pos));
        }

        /**
         * Pronoun agreement is the only cue: the text's own pronoun use, cited (F3, LIT-002A). Titles, names,
         * spellings, occupations, kinship and other nouns never establish gender or sex, so they give no cue.
         */
        void collectGenderCues() {
            for (SegmentedParagraph p : order) {
                List<Mention> ms = mentionsIn(p.paragraphId());
                for (Mention m : ms) {
                    if (m.type() != Mention.Type.PRONOUN || m.inQuote()) {
                        continue;
                    }
                    boolean subject = SUBJECT_PRONOUNS.contains(m.head());
                    boolean possessive = m.head().equals("his") || m.head().equals("her") && isPossessiveHer(p, m);
                    if (!subject && !possessive) {
                        continue;
                    }
                    List<Mention> before = personsBefore(p, m);
                    Mention target = null;
                    if (before.size() == 1 && !pronounBefore(p, m)) {
                        target = before.getFirst();
                    } else if (before.isEmpty() && subject && !pronounBefore(p, m)) {
                        List<Mention> prev = personsInPreviousSentence(p, m);
                        if (prev.size() == 1 && !pronounInSentence(p, m.sentence() - 1, m)) {
                            target = prev.getFirst();
                        }
                    }
                    if (target != null) {
                        Sentence s = p.sentenceOf(m.tokenStart());
                        cue(target, Lexicon.PRONOUNS.get(m.head()), "PRONOUN_AGREEMENT",
                                "'" + m.text() + "' follows '" + target.text() + "' with no other person between",
                                citeSentence(p, s), pos(m));
                    }
                }
            }
        }

        /** Non-pronoun narration person mentions in the same sentence before {@code m}. */
        List<Mention> personsBefore(SegmentedParagraph p, Mention m) {
            List<Mention> out = new ArrayList<>();
            for (Mention o : mentionsIn(p.paragraphId())) {
                if (o.sentence() == m.sentence() && o.end() <= m.start() && o.type() != Mention.Type.PRONOUN
                        && o.inQuote() == m.inQuote() && (o.quoteIndex() == m.quoteIndex() || !m.inQuote())
                        && o.kind() != Mention.Kind.ANIMAL) {
                    out.add(o);
                }
            }
            return out;
        }

        List<Mention> personsInPreviousSentence(SegmentedParagraph p, Mention m) {
            List<Mention> out = new ArrayList<>();
            if (m.sentence() == 0) {
                return out;
            }
            int prev = m.sentence() - 1;
            for (Mention o : mentionsIn(p.paragraphId())) {
                if (o.sentence() == prev && o.type() != Mention.Type.PRONOUN && o.inQuote() == m.inQuote()
                        && (!m.inQuote() || o.quoteIndex() == m.quoteIndex() || sameSpeakerRun(p, o, m))
                        && o.kind() != Mention.Kind.ANIMAL) {
                    out.add(o);
                }
            }
            return out;
        }

        /** Whether a third-person singular pronoun precedes {@code m} in its sentence and quotation context. */
        boolean pronounBefore(SegmentedParagraph p, Mention m) {
            for (Mention o : mentionsIn(p.paragraphId())) {
                if (o.sentence() == m.sentence() && o.end() <= m.start() && o.type() == Mention.Type.PRONOUN
                        && THIRD_SINGULAR.contains(o.head()) && o.inQuote() == m.inQuote()) {
                    return true;
                }
            }
            return false;
        }

        /** Whether sentence {@code sentence} contains a third-person singular pronoun in the same context as {@code m}. */
        boolean pronounInSentence(SegmentedParagraph p, int sentence, Mention m) {
            for (Mention o : mentionsIn(p.paragraphId())) {
                if (o.sentence() == sentence && o.type() == Mention.Type.PRONOUN && THIRD_SINGULAR.contains(o.head())
                        && o.inQuote() == m.inQuote()) {
                    return true;
                }
            }
            return false;
        }

        /**
         * Whether sentence {@code sentence} holds a third-person singular pronoun, in the same context as
         * {@code m}, that is not already linked to {@code allowed}.
         */
        boolean otherPronounInSentence(SegmentedParagraph p, int sentence, Mention m, Ent allowed) {
            for (Mention o : mentionsIn(p.paragraphId())) {
                if (o.sentence() == sentence && o.type() == Mention.Type.PRONOUN && THIRD_SINGULAR.contains(o.head())
                        && o.inQuote() == m.inQuote() && linkedEntity(o) != allowed) {
                    return true;
                }
            }
            return false;
        }

        boolean sameSpeakerRun(SegmentedParagraph p, Mention a, Mention b) {
            return a.inQuote() && b.inQuote();
        }

        boolean isPossessiveHer(SegmentedParagraph p, Mention m) {
            int next = m.tokenEnd();
            if (next >= p.tokens().size()) {
                return false;
            }
            Token t = p.tokens().get(next);
            return t.kind() == Token.Kind.WORD && t.isLowerCase() && !OBJECT_PARTICLES.contains(t.key());
        }

        Mention appositionName(SegmentedParagraph p, Mention nominal) {
            List<Token> ts = p.tokens();
            if (nominal.tokenStart() >= 2 && ts.get(nominal.tokenStart() - 1).text().equals(",")) {
                Mention name = mentionEndingAt(p, nominal.tokenStart() - 1, Mention.Type.PROPER);
                boolean closes = nominal.tokenEnd() >= ts.size() || ts.get(nominal.tokenEnd()).text().equals(",")
                        || ts.get(nominal.tokenEnd()).kind() == Token.Kind.PUNCT;
                if (name != null && closes && nominal.possessor() == null) {
                    return name;
                }
            }
            for (Mention o : mentionsIn(p.paragraphId())) {
                if (o.type() == Mention.Type.PROPER && o.tokenStart() == nominal.tokenEnd()) {
                    return o;
                }
            }
            return null;
        }

        // ----------------------------------------------------------------------------------- names

        void faithfulNames() {
            List<Mention> names = new ArrayList<>();
            for (Mention m : mentions) {
                if (m.type() == Mention.Type.PROPER) {
                    names.add(m);
                }
            }
            Map<String, Integer> clusters = BookNlpNameClusterer.cluster(names);
            Map<Integer, Ent> byCluster = new HashMap<>();
            for (Mention m : names) {
                Integer c = clusters.get(m.id());
                Ent e = c == null ? null : byCluster.get(c);
                if (e == null) {
                    e = newEntity(m, CastEntity.Origin.NAMED, m.kind());
                    if (c != null) {
                        byCluster.put(c, e);
                    }
                }
                e.nameTokens.addAll(NameKeys.parts(m));
                attach(m, e, "BOOKNLP_NAME_CLUSTER", List.of(Evidence.supports("BOOKNLP_NAME_CLUSTER",
                        "grouped by the BookNLP name-clustering port", cite(m))));
            }
        }

        void linkName(Mention m) {
            String mod = m.modifier();
            boolean epithet = mod != null && EPITHETS.contains(mod);
            boolean other = mod != null && OTHER.contains(mod);
            List<String> parts = NameKeys.parts(m);
            List<Ent> candidates = new ArrayList<>();
            List<Ent> shared = new ArrayList<>();
            List<Evidence> excluded = new ArrayList<>();
            Map<String, Boolean> extension = new HashMap<>();
            for (Ent e : entities.values()) {
                if (!e.isNamed()) {
                    continue;
                }
                boolean variant = e.nameTokens.containsAll(parts);
                boolean extends_ = !e.nameTokens.isEmpty() && parts.containsAll(e.nameTokens);
                if (!variant && !extends_) {
                    continue;
                }
                if (epithet && e.origin != CastEntity.Origin.EPITHET) {
                    shared.add(e);
                    continue;
                }
                if (!variant && (e.familySurnameOnly || blocked.containsKey(m.id() + "|" + e.id))) {
                    shared.add(e);
                    continue;
                }
                if (e.origin == CastEntity.Origin.EPITHET && epithet && !mod.equals(e.epithet)) {
                    continue;
                }
                if (e.origin == CastEntity.Origin.EPITHET && !epithet && !variant) {
                    shared.add(e);
                    continue;
                }
                candidates.add(e);
                extension.put(e.id, !variant);
            }
            if (candidates.stream().anyMatch(e -> !extension.get(e.id))
                    && candidates.stream().anyMatch(e -> extension.get(e.id))) {
                // An exact match on the full name ("Rui Okada" = "Rui Okada") outranks a shorter name it would extend.
                candidates.removeIf(e -> extension.get(e.id));
            }
            if (other) {
                List<Ent> distinguished = new ArrayList<>();
                for (Mention o : mentionsIn(m.paragraphId())) {
                    if (o.sentence() == m.sentence() && o.end() <= m.start()) {
                        Ent oe = linkedEntity(o);
                        if (oe != null && candidates.remove(oe)) {
                            distinguished.add(oe);
                        }
                    }
                }
                for (Ent d : distinguished) {
                    excluded.add(Evidence.against("OTHER_SAME_NAME", "'" + mod + " " + m.text()
                            + "' is distinguished from " + labelOf(d), citeSentence(paragraphs.get(m.paragraphId()),
                            paragraphs.get(m.paragraphId()).sentenceOf(m.tokenStart()))));
                }
                if (candidates.size() == 1) {
                    for (Ent d : distinguished) {
                        draft(d, candidates.getFirst(), IdentityProposal.Polarity.DIFFERENT,
                                IdentityProposal.Basis.TEXT_DISTINGUISHED).evidence.add(excluded.getFirst());
                    }
                }
            }
            // F3: two different printed forms of address on one name ("Mr. Penn", "Mrs. Penn") name two people
            // until the author says otherwise. This compares the printed words only; no gender is read into them.
            String form = courtesyForm(m.honorific());
            if (form != null) {
                for (Ent e : List.copyOf(candidates)) {
                    Mention used = e.mentionIds.stream().map(byId::get)
                            .filter(o -> o != null && courtesyForm(o.honorific()) != null
                                    && !form.equals(courtesyForm(o.honorific())))
                            .findFirst().orElse(null);
                    if (used != null) {
                        candidates.remove(e);
                        excluded.add(Evidence.against("TITLE_DIFFERS", "the printed title '" + m.honorific()
                                + "' differs from '" + used.honorific() + "' used for " + labelOf(e), cite(used)));
                    }
                }
            }
            if (candidates.size() == 1) {
                Ent e = candidates.getFirst();
                boolean ext = extension.getOrDefault(e.id, false);
                String basis = other ? "OTHER_SAME_NAME" : ext ? "NAME_EXTENSION" : "NAME_VARIANT";
                List<Evidence> ev = new ArrayList<>();
                ev.add(Evidence.supports(basis, "'" + m.text() + "' matches the name of " + labelOf(e), cite(e.first)));
                ev.addAll(excluded);
                if (ext) {
                    e.nameTokens.addAll(parts);
                    e.familySurnameOnly = false;
                }
                attach(m, e, basis, ev);
                for (Ent s : shared) {
                    List<Evidence> contradiction = blocked.get(m.id() + "|" + s.id);
                    if (contradiction != null && s != e) {
                        ProposalDraft d = draft(s, e, IdentityProposal.Polarity.SAME, IdentityProposal.Basis.SHARED_NAME);
                        d.evidence.add(Evidence.supports("SHARED_NAME", "'" + m.text() + "' extends the name of "
                                + labelOf(s), cite(s.first)));
                        d.evidence.addAll(contradiction);
                    } else if (s.familySurnameOnly && s != e) {
                        ProposalDraft d = draft(s, e, IdentityProposal.Polarity.SAME, IdentityProposal.Basis.SHARED_NAME);
                        d.evidence.add(Evidence.supports("SHARED_NAME", "both are called '"
                                + String.join(" ", e.nameTokens.stream().filter(s.nameTokens::contains).toList())
                                + "'", cite(s.first)));
                        d.evidence.add(Evidence.against("FAMILY_TITLE", "'" + s.first.text()
                                + "' may name any member of the family", cite(s.first)));
                    }
                }
            } else if (candidates.size() > 1) {
                List<MentionLink.Candidate> cs = new ArrayList<>();
                for (Ent e : candidates) {
                    cs.add(new MentionLink.Candidate(e.id, List.of(Evidence.supports("SHARED_NAME",
                            "'" + m.text() + "' fits " + labelOf(e), cite(e.first)))));
                }
                links.put(m.id(), new MentionLink(m.id(), MentionLink.Status.AMBIGUOUS, null,
                        m.honorific() != null ? "HONORIFIC_SURNAME_SHARED" : "NAME_SHARED", cs, excluded));
            } else {
                Ent e = newEntity(m, epithet ? CastEntity.Origin.EPITHET : CastEntity.Origin.NAMED, m.kind());
                e.nameTokens.addAll(parts);
                e.epithet = epithet ? mod : null;
                e.familySurnameOnly = parts.size() == 1 && m.honorific() != null
                        && FAMILY_TITLES.contains(m.honorific().toLowerCase(java.util.Locale.ROOT).replace(".", ""));
                attach(m, e, "NEW_NAME", excluded);
                for (Ent s : shared) {
                    ProposalDraft d = draft(s, e, IdentityProposal.Polarity.SAME, IdentityProposal.Basis.SHARED_NAME);
                    d.evidence.add(Evidence.supports("SHARED_NAME", "both are called '"
                            + String.join(" ", parts.stream().filter(s.nameTokens::contains).toList()) + "'",
                            cite(s.first)));
                    if (s.familySurnameOnly) {
                        d.evidence.add(Evidence.against("FAMILY_TITLE", "'" + s.first.text()
                                + "' may name any member of the family", cite(s.first)));
                    }
                    d.evidence.addAll(blocked.getOrDefault(m.id() + "|" + s.id, List.of()));
                    if (epithet) {
                        d.evidence.add(Evidence.against("EPITHET", "'" + mod + "' may distinguish a second "
                                + m.text(), cite(m)));
                    }
                }
            }
        }

        /**
         * Name extensions contradicted by pronouns: before the extension the short form is referred to by one
         * gender only, and from the extension on the long form by the other gender only. Only pronouns linked by
         * a sole-person rule to a proper name count.
         */
        Map<String, List<Evidence>> genderConflicts() {
            Map<String, List<Evidence>> out = new LinkedHashMap<>();
            for (Ent e : entities.values()) {
                if (!e.isNamed()) {
                    continue;
                }
                for (String mid : e.mentionIds) {
                    MentionLink l = links.get(mid);
                    if (l == null || !"NAME_EXTENSION".equals(l.basis())) {
                        continue;
                    }
                    Mention x = byId.get(mid);
                    List<String> xParts = NameKeys.parts(x);
                    Map<Lexicon.Gender, Evidence> before = new java.util.EnumMap<>(Lexicon.Gender.class);
                    Map<Lexicon.Gender, Evidence> after = new java.util.EnumMap<>(Lexicon.Gender.class);
                    for (Map.Entry<String, Mention> a : antecedent.entrySet()) {
                        Mention pr = byId.get(a.getKey());
                        Mention ant = a.getValue();
                        if (ant.type() != Mention.Type.PROPER || linkedEntity(ant) != e) {
                            continue;
                        }
                        Lexicon.Gender g = Lexicon.PRONOUNS.get(pr.head());
                        if (g != Lexicon.Gender.MALE && g != Lexicon.Gender.FEMALE) {
                            continue;
                        }
                        List<String> aParts = NameKeys.parts(ant);
                        Evidence ev = Evidence.against("PRONOUN_GENDER", "'" + pr.text() + "' refers back to '"
                                + ant.text() + "'", ant.paragraphId().equals(pr.paragraphId())
                                ? citeTokens(paragraphs.get(pr.paragraphId()), ant.tokenStart(), pr.tokenEnd())
                                : cite(pr));
                        if (pos(ant) < pos(x) && aParts.size() < xParts.size()) {
                            before.putIfAbsent(g, ev);
                        } else if (pos(ant) >= pos(x) && aParts.containsAll(xParts)) {
                            after.putIfAbsent(g, ev);
                        }
                    }
                    if (before.size() == 1 && after.size() == 1 && !before.keySet().equals(after.keySet())) {
                        out.put(mid + "|" + e.id, List.of(before.values().iterator().next(),
                                after.values().iterator().next()));
                    }
                }
            }
            return out;
        }

        // -------------------------------------------------------------------------------- nominals

        void linkNominal(Mention m) {
            SegmentedParagraph p = paragraphs.get(m.paragraphId());
            if (mode == Mode.BOOKNLP_FAITHFUL) {
                String key = m.text().toLowerCase(java.util.Locale.ROOT);
                Ent found = null;
                for (Ent e : entities.values()) {
                    if (e.origin == CastEntity.Origin.DESCRIBED && e.first.text().toLowerCase(java.util.Locale.ROOT).equals(key)) {
                        found = e;
                        break;
                    }
                }
                if (found == null) {
                    found = newEntity(m, CastEntity.Origin.DESCRIBED, m.kind());
                }
                attach(m, found, "BOOKNLP_IDENTICAL_DESCRIPTION", List.of(Evidence.supports("IDENTICAL_DESCRIPTION",
                        "same description as " + found.first.text(), cite(found.first))));
                return;
            }
            if (m.type() == Mention.Type.NOMINAL) {
                Mention name = appositionName(p, m);
                if (name != null) {
                    MentionLink nl = links.get(name.id());
                    if (nl != null && nl.status() == MentionLink.Status.LINKED) {
                        Ent e = entities.get(nl.entityId());
                        e.heads.add(m.head());
                        attach(m, e, "APPOSITION", List.of(Evidence.supports("APPOSITION",
                                "'" + m.text() + "' stands beside '" + name.text() + "'", citeTokens(p,
                                        Math.min(name.tokenStart(), m.tokenStart()), Math.max(name.tokenEnd(), m.tokenEnd())))));
                        return;
                    }
                    if (nl != null && nl.status() == MentionLink.Status.AMBIGUOUS) {
                        links.put(m.id(), MentionLink.ambiguous(m.id(), "APPOSITION_TO_AMBIGUOUS_NAME", nl.candidates()));
                        return;
                    }
                }
                if (m.possessor() != null) {
                    deferredRelational.add(m);
                    return;
                }
            }
            String det = m.type() == Mention.Type.NOMINAL ? p.tokens().get(m.tokenStart()).key() : "the";
            if (m.type() == Mention.Type.TITLE && m.tokenEnd() - m.tokenStart() == 1 && KINSHIP_TITLES.contains(m.head())) {
                deferredRelational.add(m);
                return;
            }
            String head = m.head();
            if (INDEFINITE.contains(det)) {
                Ent e = newEntity(m, CastEntity.Origin.DESCRIBED, m.kind());
                e.heads.add(head);
                lastIndefinite.put(head, e.id);
                lastIndefiniteParagraph.put(head, m.paragraphIndex());
                attach(m, e, "INDEFINITE_INTRODUCTION", List.of());
                return;
            }
            String recent = lastIndefinite.get(head);
            if (recent != null && lastIndefiniteParagraph.get(head) >= m.paragraphIndex() - 1) {
                Ent e = entities.get(recent);
                attach(m, e, "INDEFINITE_THEN_DEFINITE", List.of(Evidence.supports("INDEFINITE_THEN_DEFINITE",
                        "'" + m.text() + "' refers back to '" + e.first.text() + "'", cite(e.first))));
                return;
            }
            List<Ent> candidates = new ArrayList<>();
            for (Ent e : entities.values()) {
                if (e.heads.contains(head)) {
                    candidates.add(e);
                }
            }
            if (candidates.size() == 1) {
                Ent e = candidates.getFirst();
                attach(m, e, "DEFINITE_DESCRIPTION", List.of(Evidence.supports("DEFINITE_DESCRIPTION",
                        "'" + m.text() + "' repeats the description of " + labelOf(e), cite(e.first))));
            } else if (candidates.size() > 1) {
                List<MentionLink.Candidate> cs = new ArrayList<>();
                for (Ent e : candidates) {
                    cs.add(new MentionLink.Candidate(e.id, List.of(Evidence.supports("SAME_DESCRIPTION",
                            labelOf(e) + " was also described as '" + head + "'", cite(e.first)))));
                }
                links.put(m.id(), MentionLink.ambiguous(m.id(), "DESCRIPTION_SHARED", cs));
            } else {
                Ent e = newEntity(m, CastEntity.Origin.DESCRIBED, m.kind());
                e.heads.add(head);
                attach(m, e, "NEW_DESCRIPTION", List.of());
            }
        }

        void linkRelational(Mention m) {
            SegmentedParagraph p = paragraphs.get(m.paragraphId());
            Ent possessor = null;
            String how = null;
            String poss = m.possessor();
            if (m.type() == Mention.Type.TITLE) {
                poss = "my";
            }
            if (poss != null && (poss.equals("my") || poss.equals("our"))) {
                Attribution a = m.inQuote() ? attributionOf(m) : null;
                if (a != null && a.status() == MentionLink.Status.LINKED) {
                    possessor = entities.get(a.speaker());
                    how = "the speaker";
                }
            } else if (poss != null && Lexicon.PRONOUNS.containsKey(Lexicon.key(poss))) {
                for (Mention o : mentionsIn(m.paragraphId())) {
                    if (o.type() == Mention.Type.PRONOUN && o.start() == m.start()) {
                        possessor = linkedEntity(o);
                        how = "'" + o.text() + "'";
                    }
                }
            } else if (poss != null) {
                for (Mention o : mentionsIn(m.paragraphId())) {
                    if (o.type() == Mention.Type.PROPER && o.start() == m.start()) {
                        possessor = linkedEntity(o);
                        how = "'" + o.text() + "'";
                    }
                }
            }
            String head = m.head();
            if (possessor == null) {
                Ent e = newEntity(m, CastEntity.Origin.DESCRIBED, m.kind());
                e.heads.add(head);
                attach(m, e, "RELATION_UNANCHORED", List.of());
                return;
            }
            String key = possessor.id + "|" + head;
            Ent e = relational.get(key);
            if (e == null) {
                e = newEntity(m, CastEntity.Origin.RELATIONAL, m.kind() == Mention.Kind.UNKNOWN ? Mention.Kind.PERSON : m.kind());
                e.relation = head;
                e.relatedTo = possessor.id;
                relational.put(key, e);
                attach(m, e, "RELATION", List.of(Evidence.supports("RELATION", "'" + m.text() + "' of " + how
                        + ", " + labelOf(possessor), cite(m))));
            } else {
                attach(m, e, "SAME_RELATION", List.of(Evidence.supports("SAME_RELATION", "'" + m.text()
                        + "' is again the " + head + " of " + labelOf(possessor), cite(e.first))));
            }
        }

        Attribution attributionOf(Mention m) {
            SegmentedParagraph p = paragraphs.get(m.paragraphId());
            int q = m.quoteIndex();
            while (q >= 0 && p.quotes().get(q).depth() > 0) {
                Attribution nested = attributions.get(quoteId(p.paragraphId(), q));
                if (nested != null) {
                    return nested;
                }
                q = p.quotes().get(q).parent();
            }
            return q < 0 ? null : attributions.get(quoteId(p.paragraphId(), q));
        }

        // -------------------------------------------------------------------------------- pronouns

        void linkPronoun(Mention m, Attribution quote) {
            if (!THIRD_SINGULAR.contains(m.head())) {
                return;
            }
            SegmentedParagraph p = paragraphs.get(m.paragraphId());
            Lexicon.Gender g = Lexicon.PRONOUNS.get(m.head());
            Set<String> exclude = new HashSet<>();
            if (quote != null) {
                if (quote.speaker() != null) {
                    exclude.add(quote.speaker());
                }
                exclude.addAll(quote.addressees());
            }
            boolean object = m.head().equals("him") || m.head().equals("her") && !isPossessiveHer(p, m);
            boolean reflexive = m.head().endsWith("self");
            if (reflexive) {
                for (Mention o : mentionsIn(p.paragraphId())) {
                    if (o.sentence() == m.sentence() && o.end() <= m.start() && o.inQuote() == m.inQuote()) {
                        MentionLink sl = links.get(o.id());
                        if (sl != null && sl.status() == MentionLink.Status.LINKED) {
                            attach(m, entities.get(sl.entityId()), "REFLEXIVE_OF_SUBJECT", List.of(Evidence.supports(
                                    "REFLEXIVE_OF_SUBJECT", "'" + m.text() + "' refers to the subject '" + o.text() + "'",
                                    cite(o))));
                        } else if (sl != null && sl.status() == MentionLink.Status.AMBIGUOUS) {
                            links.put(m.id(), MentionLink.ambiguous(m.id(), "REFLEXIVE_OF_AMBIGUOUS_SUBJECT",
                                    sl.candidates()));
                        }
                        return;
                    }
                }
                return;
            }
            Mention clauseSubject = null;
            for (Mention o : personsBefore(p, m)) {
                clauseSubject = o;
                break;
            }
            if (SUBJECT_PRONOUNS.contains(m.head()) && personsBefore(p, m).isEmpty() && !pronounBefore(p, m)
                    && m.sentence() > 0) {
                List<Ent> prev = new ArrayList<>();
                for (Mention o : personsInPreviousSentence(p, m)) {
                    Ent e = linkedEntity(o);
                    if (e != null && !exclude.contains(e.id) && compatible(genderAt(e, pos(m)), g) && !prev.contains(e)) {
                        prev.add(e);
                    }
                }
                if (prev.size() == 1 && personsInPreviousSentence(p, m).size() == 1
                        && !otherPronounInSentence(p, m.sentence() - 1, m, prev.getFirst())) {
                    Ent e = prev.getFirst();
                    antecedent.put(m.id(), personsInPreviousSentence(p, m).getFirst());
                    attach(m, e, "SOLE_PERSON_IN_PREVIOUS_SENTENCE", List.of(Evidence.supports(
                            "SOLE_PERSON_IN_PREVIOUS_SENTENCE", "'" + m.text() + "' follows a sentence naming only "
                                    + labelOf(e), citeSentence(p, p.sentences().get(m.sentence() - 1)))));
                    return;
                }
            }
            if (!object && !reflexive && !pronounBefore(p, m)) {
                List<Mention> before = personsBefore(p, m);
                if (before.size() == 1) {
                    Ent e = linkedEntity(before.getFirst());
                    if (e != null && !exclude.contains(e.id) && compatible(genderAt(e, pos(m)), g)) {
                        antecedent.put(m.id(), before.getFirst());
                        attach(m, e, "SOLE_PERSON_EARLIER_IN_SENTENCE", List.of(Evidence.supports(
                                "SOLE_PERSON_EARLIER_IN_SENTENCE", "'" + m.text() + "' follows '" + before.getFirst().text()
                                        + "', the only person named earlier in the sentence", cite(before.getFirst()))));
                        return;
                    }
                }
            }
            Map<String, Mention> lastMention = new LinkedHashMap<>();
            for (SegmentedParagraph wp : window(p)) {
                for (Mention o : mentionsIn(wp.paragraphId())) {
                    // A pronoun already resolved keeps its character in the scene ("Lina gave him the sign"):
                    // without it, a character carried only by pronouns drops out and another looks unique.
                    if (pos(o) >= pos(m) || o.type() == Mention.Type.PRONOUN && links.get(o.id()) == null) {
                        continue;
                    }
                    if (quote == null && o.inQuote()) {
                        continue;
                    }
                    Ent e = linkedEntity(o);
                    if (e != null) {
                        lastMention.remove(e.id);
                        lastMention.put(e.id, o);
                    }
                }
            }
            List<String> order = new ArrayList<>(lastMention.keySet());
            java.util.Collections.reverse(order);
            if (!m.inQuote() && personsBefore(p, m).isEmpty()) {
                for (Mention o : mentionsIn(p.paragraphId())) {
                    if (o.sentence() == m.sentence() && o.start() > m.end() && !o.inQuote()
                            && o.type() != Mention.Type.PRONOUN) {
                        Ent ce = linkedEntity(o);
                        if (ce != null && o.subjectLike() && !order.contains(ce.id)) {
                            order.addFirst(ce.id);
                            lastMention.put(ce.id, o);
                        }
                        break;
                    }
                }
            }
            List<MentionLink.Candidate> cands = new ArrayList<>();
            List<Evidence> excluded = new ArrayList<>();
            for (String id : order) {
                Ent e = entities.get(id);
                Mention last = lastMention.get(id);
                if (exclude.contains(id)) {
                    continue;
                }
                if (!compatible(genderAt(e, pos(m)), g)) {
                    continue;
                }
                if (object && !reflexive && clauseSubject != null && linkedEntity(clauseSubject) == e) {
                    excluded.add(Evidence.against("OBJECT_NOT_SUBJECT", "'" + m.text()
                            + "' cannot be the subject of its own clause, " + labelOf(e), cite(clauseSubject)));
                    continue;
                }
                if (reflexive && clauseSubject != null && linkedEntity(clauseSubject) != e) {
                    continue;
                }
                cands.add(new MentionLink.Candidate(id, List.of(Evidence.supports("COMPATIBLE_ANTECEDENT",
                        labelOf(e) + " was mentioned nearby", cite(last)))));
            }
            if (cands.size() == 1 || (!cands.isEmpty() && mode == Mode.BOOKNLP_FAITHFUL)) {
                MentionLink.Candidate c = cands.getFirst();
                List<Evidence> ev = new ArrayList<>(c.evidence());
                ev.addAll(excluded);
                attach(m, entities.get(c.entityId()), cands.size() == 1 ? "UNIQUE_COMPATIBLE_ANTECEDENT"
                        : "MOST_RECENT_COMPATIBLE", ev);
            } else if (cands.size() > 1) {
                links.put(m.id(), new MentionLink(m.id(), MentionLink.Status.AMBIGUOUS, null,
                        "SEVERAL_COMPATIBLE_ANTECEDENTS", cands, excluded));
            }
        }

        /** The paragraph itself and the two previous non-empty paragraphs of the same chapter, oldest first. */
        List<SegmentedParagraph> window(SegmentedParagraph p) {
            List<SegmentedParagraph> out = new ArrayList<>();
            int chapter = chapterOf.get(p.paragraphId());
            int i = p.globalIndex() - 1;
            while (i >= 0 && out.size() < 2) {
                SegmentedParagraph q = order.get(i);
                if (chapterOf.get(q.paragraphId()) != chapter) {
                    break;
                }
                if (!q.tokens().isEmpty()) {
                    out.addFirst(q);
                }
                i--;
            }
            out.add(p);
            return out;
        }

        void linkQuotePerson(Mention m) {
            Attribution a = attributionOf(m);
            if (a == null) {
                return;
            }
            if (Lexicon.FIRST_PERSON.contains(m.head())) {
                if (a.status() == MentionLink.Status.LINKED) {
                    attach(m, entities.get(a.speaker()), "FIRST_PERSON_IS_SPEAKER", List.of());
                } else if (a.status() == MentionLink.Status.AMBIGUOUS) {
                    List<MentionLink.Candidate> cs = new ArrayList<>();
                    for (String c : a.candidates()) {
                        cs.add(new MentionLink.Candidate(c, List.of()));
                    }
                    links.put(m.id(), MentionLink.ambiguous(m.id(), "SPEAKER_AMBIGUOUS", cs));
                }
            } else if (Lexicon.SECOND_PERSON.contains(m.head()) && !m.head().startsWith("yourselves")
                    && a.addressees().size() == 1) {
                attach(m, entities.get(a.addressees().getFirst()), "SECOND_PERSON_IS_ADDRESSEE", List.of());
            }
        }

        // ------------------------------------------------------------------------------- speakers

        void attributeTopLevelQuotes() {
            Map<String, String> paragraphSpeaker = new HashMap<>();
            Map<String, Boolean> quoteInitial = new HashMap<>();
            for (SegmentedParagraph p : order) {
                List<QuoteSpan> top = new ArrayList<>();
                for (QuoteSpan q : p.quotes()) {
                    if (q.depth() == 0) {
                        top.add(q);
                    }
                }
                if (top.isEmpty()) {
                    continue;
                }
                quoteInitial.put(p.paragraphId(), top.getFirst().openToken() <= 0);
                Map<Integer, Attribution> tagged = new HashMap<>();
                for (QuoteSpan q : top) {
                    Attribution a = tag(p, q);
                    if (a != null) {
                        tagged.put(q.index(), a);
                    }
                }
                for (QuoteSpan q : top) {
                    Attribution a = tagged.get(q.index());
                    if (a == null) {
                        a = continuation(p, q, top, tagged);
                    }
                    if (a == null && q.continuesPrevious()) {
                        a = previousParagraphSpeaker(p);
                    }
                    if (a == null) {
                        a = paragraphActor(p);
                    }
                    if (a == null) {
                        a = alternation(p, paragraphSpeaker, quoteInitial);
                    }
                    if (a == null) {
                        a = new Attribution(MentionLink.Status.UNRESOLVED, null, "NO_EVIDENCE", false, List.of(),
                                List.of(), List.of(), null, QuoteAttribution.Mode.SPOKEN);
                    }
                    attributions.put(quoteId(p.paragraphId(), q.index()), a);
                }
                Attribution last = attributions.get(quoteId(p.paragraphId(), top.getLast().index()));
                paragraphSpeaker.put(p.paragraphId(), last.status() == MentionLink.Status.LINKED ? last.speaker() : null);
            }
            inferAddressees(paragraphSpeaker);
        }

        Attribution fromTagMention(SegmentedParagraph p, Mention speaker, int verb, String basis,
                                   QuoteAttribution.Mode qm) {
            List<Token> ts = p.tokens();
            List<String> addressees = new ArrayList<>();
            String addresseeBasis = null;
            int after = verb + 1;
            if (after < ts.size() && ts.get(after).key().equals("to")) {
                after++;
            }
            if (after < ts.size() && (ADDRESS_VERBS.contains(ts.get(verb).key()) || ts.get(verb + 1).key().equals("to"))) {
                Mention addr = mentionStartingAt(p, after, true);
                if (addr != null && addr != speaker) {
                    Ent ae = linkedEntity(addr);
                    if (ae != null) {
                        addressees.add(ae.id);
                        addresseeBasis = "TAG_ADDRESSEE";
                    }
                }
            }
            Citation tagCite = citeTokens(p, Math.min(speaker.tokenStart(), verb), Math.max(speaker.tokenEnd(), verb + 1));
            MentionLink l = links.get(speaker.id());
            List<Evidence> ev = List.of(Evidence.supports(basis, "speech tag '" + tagCite.text() + "'", tagCite));
            if (l != null && l.status() == MentionLink.Status.LINKED) {
                return new Attribution(MentionLink.Status.LINKED, l.entityId(), basis, false, List.of(), ev, addressees,
                        addresseeBasis, qm);
            }
            if (l != null && l.status() == MentionLink.Status.AMBIGUOUS) {
                return new Attribution(MentionLink.Status.AMBIGUOUS, null, basis + "_AMBIGUOUS_REFERENT", false,
                        l.candidateIds(), ev, addressees, addresseeBasis, qm);
            }
            return new Attribution(MentionLink.Status.UNRESOLVED, null, basis + "_UNRESOLVED_REFERENT", false,
                    List.of(), ev, addressees, addresseeBasis, qm);
        }

        boolean isTagVerb(Token t) {
            return Lexicon.SPEECH_VERBS.contains(t.key()) || WRITING_VERBS.contains(t.key());
        }

        Attribution tag(SegmentedParagraph p, QuoteSpan q) {
            List<Token> ts = p.tokens();
            if (q.closed() && q.closeToken() >= 0) {
                int j = q.closeToken() + 1;
                if (j < ts.size() && ts.get(j).text().equals(",")) {
                    j++;
                }
                Mention sm = mentionStartingAt(p, j, true);
                if (sm != null && !sm.inQuote() && sm.tokenEnd() < ts.size() && isTagVerb(ts.get(sm.tokenEnd()))) {
                    return fromTagMention(p, sm, sm.tokenEnd(), "TAG_AFTER", modeOf(ts.get(sm.tokenEnd())));
                }
                if (j < ts.size() && isTagVerb(ts.get(j))) {
                    Mention inv = mentionStartingAt(p, j + 1, true);
                    if (inv != null && !inv.inQuote()) {
                        return fromTagMention(p, inv, j, "TAG_INVERTED", modeOf(ts.get(j)));
                    }
                }
            }
            if (q.openToken() > 0) {
                Sentence s = p.sentenceOf(q.openToken());
                int limit = Math.max(s.tokenStart(), q.openToken() - 30);
                for (int v = q.openToken() - 1; v >= limit; v--) {
                    if (p.inQuote(v) && p.quoteAt(v) != q.index()) {
                        break;
                    }
                    if (!isTagVerb(ts.get(v))) {
                        continue;
                    }
                    boolean writing = WRITING_VERBS.contains(ts.get(v).key());
                    if (!writing && q.openToken() - v > 6) {
                        break;
                    }
                    Mention subject = null;
                    // A name or description directly before the verb is its subject ("..., and Sefa said"),
                    // even when an earlier clause of the sentence names someone else.
                    for (Mention o : mentionsIn(p.paragraphId())) {
                        if (o.tokenEnd() == v && o.tokenStart() >= s.tokenStart() && !o.inQuote()
                                && o.type() != Mention.Type.PRONOUN) {
                            subject = o;
                            break;
                        }
                    }
                    for (Mention o : mentionsIn(p.paragraphId())) {
                        if (subject != null) {
                            break;
                        }
                        if (o.tokenEnd() <= v && o.tokenStart() >= s.tokenStart() && !o.inQuote()) {
                            subject = o;
                        }
                    }
                    if (subject != null) {
                        return fromTagMention(p, subject, v, "TAG_BEFORE", modeOf(ts.get(v)));
                    }
                }
            }
            return null;
        }

        static QuoteAttribution.Mode modeOf(Token verb) {
            return WRITING_VERBS.contains(verb.key()) ? QuoteAttribution.Mode.WRITTEN : QuoteAttribution.Mode.SPOKEN;
        }

        Attribution continuation(SegmentedParagraph p, QuoteSpan q, List<QuoteSpan> top, Map<Integer, Attribution> tagged) {
            Attribution best = null;
            for (QuoteSpan o : top) {
                Attribution a = tagged.get(o.index());
                if (a == null) {
                    continue;
                }
                if (o.index() < q.index() || best == null) {
                    best = a;
                }
            }
            if (best == null) {
                return null;
            }
            return new Attribution(best.status(), best.speaker(), "SAME_PARAGRAPH", false, best.candidates(),
                    best.evidence(), best.addressees(), best.addresseeBasis(), best.mode());
        }

        Attribution previousParagraphSpeaker(SegmentedParagraph p) {
            for (int i = p.globalIndex() - 1; i >= 0; i--) {
                SegmentedParagraph q = order.get(i);
                if (q.quotes().isEmpty()) {
                    continue;
                }
                Attribution a = attributions.get(quoteId(q.paragraphId(), q.quotes().getLast().index()));
                if (a == null) {
                    return null;
                }
                return new Attribution(a.status(), a.speaker(), "QUOTE_CONTINUES", a.inferred(), a.candidates(),
                        a.evidence(), a.addressees(), a.addresseeBasis(), a.mode());
            }
            return null;
        }

        Attribution paragraphActor(SegmentedParagraph p) {
            Set<String> actors = new LinkedHashSet<>();
            Mention cited = null;
            for (Mention m : mentionsIn(p.paragraphId())) {
                if (m.inQuote() || m.type() == Mention.Type.PRONOUN && links.get(m.id()) == null) {
                    continue;
                }
                if (!m.subjectLike() || !m.sentenceInitial() && m.type() != Mention.Type.PRONOUN) {
                    continue;
                }
                MentionLink l = links.get(m.id());
                if (l == null || l.status() != MentionLink.Status.LINKED) {
                    return null;
                }
                actors.add(l.entityId());
                cited = m;
            }
            if (actors.size() != 1 || entities.get(actors.iterator().next()).kind == Mention.Kind.ANIMAL) {
                return null;
            }
            Citation c = citeSentence(p, p.sentenceOf(cited.tokenStart()));
            return new Attribution(MentionLink.Status.LINKED, actors.iterator().next(), "PARAGRAPH_ACTOR", true,
                    List.of(), List.of(Evidence.supports("PARAGRAPH_ACTOR", "the only person acting in the paragraph",
                    c)), List.of(), null, QuoteAttribution.Mode.SPOKEN);
        }

        Attribution alternation(SegmentedParagraph p, Map<String, String> paragraphSpeaker, Map<String, Boolean> quoteInitial) {
            if (!Boolean.TRUE.equals(quoteInitial.get(p.paragraphId()))) {
                return null;
            }
            List<SegmentedParagraph> prev = previousDialogue(p, 2);
            if (prev.size() < 2) {
                return null;
            }
            String b = paragraphSpeaker.get(prev.get(0).paragraphId());
            String a = paragraphSpeaker.get(prev.get(1).paragraphId());
            if (a == null || b == null || a.equals(b)) {
                return null;
            }
            List<Evidence> ev = new ArrayList<>();
            ev.add(Evidence.supports("ALTERNATION", labelOf(entities.get(a)) + " spoke two turns earlier",
                    Citations.of(book, prev.get(1).paragraphId(), 0, prev.get(1).text().length())));
            ev.add(Evidence.supports("ALTERNATION", labelOf(entities.get(b)) + " spoke the previous turn",
                    Citations.of(book, prev.get(0).paragraphId(), 0, prev.get(0).text().length())));
            return new Attribution(MentionLink.Status.LINKED, a, "ALTERNATION", true, List.of(), ev, List.of(), null,
                    QuoteAttribution.Mode.SPOKEN);
        }

        /** Up to {@code n} immediately preceding non-empty paragraphs, nearest first, stopping at a paragraph without dialogue. */
        List<SegmentedParagraph> previousDialogue(SegmentedParagraph p, int n) {
            List<SegmentedParagraph> out = new ArrayList<>();
            int chapter = chapterOf.get(p.paragraphId());
            for (int i = p.globalIndex() - 1; i >= 0 && out.size() < n; i--) {
                SegmentedParagraph q = order.get(i);
                if (q.tokens().isEmpty()) {
                    continue;
                }
                if (chapterOf.get(q.paragraphId()) != chapter || q.quotes().isEmpty()) {
                    break;
                }
                out.add(q);
            }
            return out;
        }

        List<SegmentedParagraph> nextDialogue(SegmentedParagraph p, int n) {
            List<SegmentedParagraph> out = new ArrayList<>();
            int chapter = chapterOf.get(p.paragraphId());
            for (int i = p.globalIndex() + 1; i < order.size() && out.size() < n; i++) {
                SegmentedParagraph q = order.get(i);
                if (q.tokens().isEmpty()) {
                    continue;
                }
                if (chapterOf.get(q.paragraphId()) != chapter || q.quotes().isEmpty()) {
                    break;
                }
                out.add(q);
            }
            return out;
        }

        void inferAddressees(Map<String, String> paragraphSpeaker) {
            for (SegmentedParagraph p : order) {
                String a = paragraphSpeaker.get(p.paragraphId());
                if (a == null) {
                    continue;
                }
                List<SegmentedParagraph> prev = previousDialogue(p, 2);
                List<SegmentedParagraph> next = nextDialogue(p, 2);
                String partner = null;
                String p1 = prev.isEmpty() ? null : paragraphSpeaker.get(prev.get(0).paragraphId());
                String p2 = prev.size() < 2 ? null : paragraphSpeaker.get(prev.get(1).paragraphId());
                String n1 = next.isEmpty() ? null : paragraphSpeaker.get(next.get(0).paragraphId());
                String n2 = next.size() < 2 ? null : paragraphSpeaker.get(next.get(1).paragraphId());
                if (p1 != null && !p1.equals(a) && (p1.equals(n1) || a.equals(p2))) {
                    partner = p1;
                } else if (n1 != null && !n1.equals(a) && a.equals(n2)) {
                    partner = n1;
                }
                if (partner == null) {
                    continue;
                }
                for (QuoteSpan q : p.quotes()) {
                    String id = quoteId(p.paragraphId(), q.index());
                    Attribution at = attributions.get(id);
                    if (q.depth() != 0 || at == null || !at.addressees().isEmpty()) {
                        continue;
                    }
                    attributions.put(id, new Attribution(at.status(), at.speaker(), at.basis(), at.inferred(),
                            at.candidates(), at.evidence(), List.of(partner), "CONVERSATION_PARTNER", at.mode()));
                }
            }
        }

        void attributeNestedQuotes() {
            for (SegmentedParagraph p : order) {
                for (QuoteSpan q : p.quotes()) {
                    if (q.depth() == 0) {
                        continue;
                    }
                    Attribution a = nestedTag(p, q);
                    if (a == null) {
                        a = new Attribution(MentionLink.Status.UNRESOLVED, null, "NO_EVIDENCE", false, List.of(),
                                List.of(), List.of(), null, QuoteAttribution.Mode.SPOKEN);
                    }
                    attributions.put(quoteId(p.paragraphId(), q.index()), a);
                }
            }
        }

        Attribution nestedTag(SegmentedParagraph p, QuoteSpan q) {
            List<Token> ts = p.tokens();
            if (q.openToken() <= 0) {
                return null;
            }
            for (int v = q.openToken() - 1; v >= Math.max(0, q.openToken() - 6); v--) {
                if (!isTagVerb(ts.get(v))) {
                    continue;
                }
                Sentence s = p.sentenceOf(v);
                Mention subject = null;
                for (Mention o : mentionsIn(p.paragraphId())) {
                    if (o.tokenEnd() <= v && o.tokenStart() >= s.tokenStart() && o.quoteIndex() == q.parent()) {
                        subject = o;
                        break;
                    }
                }
                if (subject != null) {
                    return fromTagMention(p, subject, v, "TAG_BEFORE", modeOf(ts.get(v)));
                }
            }
            return null;
        }

        // -------------------------------------------------------------------------------- hearers

        List<QuoteAttribution> buildQuotes() {
            Map<String, Set<String>> notHeard = notHeard();
            List<QuoteAttribution> out = new ArrayList<>();
            for (SegmentedParagraph p : order) {
                for (QuoteSpan q : p.quotes()) {
                    String id = quoteId(p.paragraphId(), q.index());
                    Attribution a = attributions.get(id);
                    if (a == null) {
                        continue;
                    }
                    String reportedBy = null;
                    if (q.depth() > 0) {
                        Attribution parent = attributions.get(quoteId(p.paragraphId(), q.parent()));
                        reportedBy = parent != null ? parent.speaker() : null;
                    }
                    Set<String> nh = notHeard.getOrDefault(id, Set.of());
                    List<String> possible = new ArrayList<>();
                    if (q.depth() == 0) {
                        for (String e : scenePresence(p)) {
                            if (!e.equals(a.speaker()) && !a.addressees().contains(e) && !nh.contains(e)) {
                                possible.add(e);
                            }
                        }
                    }
                    Citation content = Citations.of(book, p.paragraphId(), q.contentStart(), q.contentEnd());
                    String qid = "q:" + p.paragraphId() + ":" + q.contentStart() + "-" + q.contentEnd();
                    out.add(new QuoteAttribution(qid, content, q.depth(), a.mode(), a.status(), a.speaker(), a.basis(),
                            a.inferred(), a.candidates(), a.evidence(), reportedBy, a.addressees(), a.addresseeBasis(),
                            possible, List.copyOf(nh)));
                }
            }
            return out;
        }

        /** Entities acting in narration in the scene: the same chapter, the paragraph and up to six before it. */
        List<String> scenePresence(SegmentedParagraph p) {
            Set<String> out = new LinkedHashSet<>();
            int chapter = chapterOf.get(p.paragraphId());
            for (int i = Math.max(0, p.globalIndex() - 6); i <= p.globalIndex(); i++) {
                SegmentedParagraph q = order.get(i);
                if (chapterOf.get(q.paragraphId()) != chapter) {
                    continue;
                }
                for (Mention m : mentionsIn(q.paragraphId())) {
                    if (m.inQuote() || !(m.sentenceInitial() && m.subjectLike())) {
                        continue;
                    }
                    Ent e = linkedEntity(m);
                    if (e != null && e.kind != Mention.Kind.ANIMAL) {
                        out.add(e.id);
                    }
                }
                for (QuoteSpan qs : q.quotes()) {
                    Attribution a = attributions.get(quoteId(q.paragraphId(), qs.index()));
                    if (a != null && qs.depth() == 0 && pos0(q) <= pos0(p)) {
                        if (a.speaker() != null) {
                            out.add(a.speaker());
                        }
                        out.addAll(a.addressees());
                    }
                }
            }
            return new ArrayList<>(out);
        }

        static long pos0(SegmentedParagraph p) {
            return p.globalIndex();
        }

        /** Quotation id to entities the narration says did not hear it. */
        Map<String, Set<String>> notHeard() {
            Map<String, Set<String>> out = new HashMap<>();
            for (SegmentedParagraph p : order) {
                List<Token> ts = p.tokens();
                for (Sentence s : p.sentences()) {
                    boolean noneOfIt = false;
                    boolean cue = false;
                    for (int i = s.tokenStart(); i < s.tokenEnd(); i++) {
                        if (p.inQuote(i)) {
                            continue;
                        }
                        String k = ts.get(i).key();
                        String next = i + 1 < s.tokenEnd() ? ts.get(i + 1).key() : "";
                        String prev = i > s.tokenStart() ? ts.get(i - 1).key() : "";
                        if (k.equals("heard") && (next.equals("none") || next.equals("nothing"))) {
                            cue = true;
                            noneOfIt = true;
                        }
                        if ((k.equals("hear") || k.equals("heard")) && (prev.equals("not") || prev.equals("never")
                                || prev.equals("n't"))) {
                            cue = true;
                        }
                        if (k.equals("asleep") || k.equals("earshot")) {
                            cue = true;
                        }
                    }
                    if (!cue) {
                        continue;
                    }
                    Ent subject = null;
                    for (Mention m : mentionsIn(p.paragraphId())) {
                        if (m.sentence() == s.index() && !m.inQuote()) {
                            subject = linkedEntity(m);
                            break;
                        }
                    }
                    if (subject == null) {
                        continue;
                    }
                    List<SegmentedParagraph> scope = new ArrayList<>();
                    scope.add(p);
                    int back = noneOfIt ? 6 : 1;
                    int chapter = chapterOf.get(p.paragraphId());
                    for (int i = p.globalIndex() - 1; i >= Math.max(0, p.globalIndex() - back); i--) {
                        if (chapterOf.get(order.get(i).paragraphId()) == chapter) {
                            scope.add(order.get(i));
                        }
                    }
                    for (SegmentedParagraph sp : scope) {
                        for (QuoteSpan q : sp.quotes()) {
                            out.computeIfAbsent(quoteId(sp.paragraphId(), q.index()), k -> new LinkedHashSet<>())
                                    .add(subject.id);
                        }
                    }
                }
            }
            return out;
        }

        // ------------------------------------------------------------------------------ proposals

        ProposalDraft draft(Ent x, Ent y, IdentityProposal.Polarity polarity, IdentityProposal.Basis basis) {
            Ent a = pos(x.first) <= pos(y.first) ? x : y;
            Ent b = a == x ? y : x;
            String key = a.id + "|" + b.id;
            ProposalDraft d = proposals.get(key);
            if (d == null) {
                d = new ProposalDraft(a.id, b.id, polarity, basis);
                proposals.put(key, d);
            } else if (basis.ordinal() < d.basis.ordinal()) {
                d.basis = basis;
                d.polarity = polarity;
            }
            return d;
        }

        void proposeAssertedIdentities() {
            for (SegmentedParagraph p : order) {
                List<Token> ts = p.tokens();
                for (Mention a : mentionsIn(p.paragraphId())) {
                    int c = a.tokenEnd();
                    if (c >= ts.size()) {
                        continue;
                    }
                    // "He was Tomas Hale" / "He was not Ito Sato"
                    if (COPULA.contains(ts.get(c).key())) {
                        int b = c + 1;
                        boolean negated = false;
                        if (b < ts.size() && (ts.get(b).key().equals("not") || ts.get(b).key().equals("never"))) {
                            negated = true;
                            b++;
                        }
                        Mention bm = mentionStartingAt(p, b, false);
                        if (bm != null && bm.type() == Mention.Type.PROPER && bm.quoteIndex() == a.quoteIndex()) {
                            assertIdentity(p, a, bm, negated, a.tokenStart(), bm.tokenEnd());
                        }
                    }
                    // "calls him Old Crow"
                    if (a.type() == Mention.Type.PRONOUN && a.tokenStart() > 0
                            && NAMING_VERBS.contains(ts.get(a.tokenStart() - 1).key())) {
                        Mention bm = mentionStartingAt(p, a.tokenEnd(), false);
                        if (bm != null && bm.type() == Mention.Type.PROPER) {
                            Mention antecedent = a;
                            if (linkedEntity(a) == null) {
                                List<Mention> prev = personsInPreviousSentence(p, a);
                                if (prev.size() == 1) {
                                    antecedent = prev.getFirst();
                                }
                            }
                            assertIdentity(p, antecedent, bm, false, a.tokenStart() - 1, bm.tokenEnd());
                        }
                    }
                }
            }
        }

        void assertIdentity(SegmentedParagraph p, Mention a, Mention b, boolean negated, int from, int to) {
            Ent ea = linkedEntity(a);
            Ent eb = linkedEntity(b);
            if (ea == null || eb == null || ea == eb) {
                return;
            }
            IdentityProposal.Basis basis = a.inQuote() || b.inQuote() ? IdentityProposal.Basis.CHARACTER_ASSERTED
                    : IdentityProposal.Basis.TEXT_ASSERTED;
            IdentityProposal.Polarity pol = negated ? IdentityProposal.Polarity.DIFFERENT : IdentityProposal.Polarity.SAME;
            ProposalDraft d = draft(ea, eb, pol, basis);
            Citation c = citeTokens(p, from, to);
            String who = basis == IdentityProposal.Basis.CHARACTER_ASSERTED ? "a character says" : "the narrator says";
            d.evidence.add(negated ? Evidence.against(basis.name(), who + " '" + c.text() + "'", c)
                    : Evidence.supports(basis.name(), who + " '" + c.text() + "'", c));
        }

        void proposeRelationalIdentities() {
            for (Ent r : List.copyOf(entities.values())) {
                if (r.origin != CastEntity.Origin.RELATIONAL || r.relatedTo == null) {
                    continue;
                }
                Ent owner = entities.get(r.relatedTo);
                for (Ent n : entities.values()) {
                    if (!n.isNamed() || n == owner || n == r) {
                        continue;
                    }
                    List<Evidence> ev = new ArrayList<>();
                    Set<String> sharedTokens = new LinkedHashSet<>(n.nameTokens);
                    sharedTokens.retainAll(owner.nameTokens);
                    if (!sharedTokens.isEmpty() && owner.isNamed()) {
                        ev.add(Evidence.supports("SHARED_FAMILY_NAME", labelOf(n) + " shares the name '"
                                + String.join(" ", sharedTokens) + "' with " + labelOf(owner), cite(n.first)));
                    }
                    Mention near = adjacentNamedMention(r, n);
                    if (near != null) {
                        ev.add(Evidence.supports("NAMED_IN_NEXT_SENTENCE", labelOf(n) + " is named right after '"
                                + r.first.text() + "'", cite(near)));
                    }
                    if (ev.isEmpty()) {
                        continue;
                    }
                    ProposalDraft d = draft(r, n, IdentityProposal.Polarity.SAME, IdentityProposal.Basis.RELATIONAL);
                    d.evidence.add(Evidence.supports("RELATION", "'" + r.first.text() + "' is " + labelOf(owner)
                            + "'s " + r.relation, cite(r.first)));
                    d.evidence.addAll(ev);
                }
            }
        }

        Mention adjacentNamedMention(Ent r, Ent n) {
            for (String mid : r.mentionIds) {
                Mention rm = byId.get(mid);
                for (Mention o : mentionsIn(rm.paragraphId())) {
                    if (o.type() == Mention.Type.PROPER && (o.sentence() == rm.sentence() + 1 || o.sentence() == rm.sentence()
                            && o.start() > rm.end()) && linkedEntity(o) == n) {
                        return o;
                    }
                }
            }
            return null;
        }

        // ---------------------------------------------------------------------------------- output

        String labelOf(Ent e) {
            if (e.origin == CastEntity.Origin.RELATIONAL && e.relatedTo != null) {
                return labelOf(entities.get(e.relatedTo)) + "'s " + e.relation;
            }
            if (e.origin == CastEntity.Origin.EPITHET) {
                return e.epithet + " " + longestName(e);
            }
            if (e.origin == CastEntity.Origin.NAMED) {
                return longestName(e);
            }
            String t = e.first.text();
            return Character.toLowerCase(t.charAt(0)) + t.substring(1);
        }

        String longestName(Ent e) {
            // The first proper mention with the most name parts. Equivalent to a full scan in list
            // order, because earlier mentions never change and later ones are visited in order.
            for (int i = e.namesScanned; i < e.mentionIds.size(); i++) {
                Mention m = byId.get(e.mentionIds.get(i));
                if (m.type() != Mention.Type.PROPER) {
                    continue;
                }
                int n = m.nameParts().size();
                if (n > e.longestParts) {
                    e.longestParts = n;
                    e.longest = String.join(" ", m.nameParts());
                }
            }
            e.namesScanned = e.mentionIds.size();
            return e.longest != null ? e.longest : e.first.text();
        }

        Cast build() {
            List<CastEntity> ents = new ArrayList<>();
            List<Ent> sorted = new ArrayList<>(entities.values());
            sorted.sort(Comparator.comparingLong(e -> pos(e.first)));
            for (Ent e : sorted) {
                List<Evidence> gev = new ArrayList<>();
                for (GenderCue c : e.cues) {
                    gev.add(c.evidence());
                }
                List<String> ids = new ArrayList<>(e.mentionIds);
                ids.sort(Comparator.comparingLong(id -> pos(byId.get(id))));
                ents.add(new CastEntity(e.id, labelOf(e), e.origin, e.kind, genderAt(e, Long.MAX_VALUE), cite(e.first),
                        ids, new ArrayList<>(e.names), gev, e.relation, e.relatedTo));
            }
            Map<String, MentionLink> orderedLinks = new LinkedHashMap<>();
            for (Mention m : mentions) {
                orderedLinks.put(m.id(), links.get(m.id()));
            }
            List<IdentityProposal> props = new ArrayList<>();
            for (ProposalDraft d : proposals.values()) {
                props.add(new IdentityProposal("same:" + d.a + "|" + d.b, d.a, d.b, d.polarity, d.basis, d.evidence));
            }
            return new Cast(mode, mentions, ents, orderedLinks, buildQuotes(), props);
        }
    }
}
