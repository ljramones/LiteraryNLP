package org.dynamisengine.literarynlp.assessment;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.UnaryOperator;
import org.dynamisengine.literarynlp.contract.Outcome;
import org.dynamisengine.literarynlp.contract.Status;
import org.dynamisengine.literarynlp.contract.TypedDigest;
import org.dynamisengine.literarynlp.journal.AppendRequest;
import org.dynamisengine.literarynlp.journal.Cancellation;
import org.dynamisengine.literarynlp.journal.Commit;
import org.dynamisengine.literarynlp.journal.Entry;
import org.dynamisengine.literarynlp.journal.JournalStore;
import org.dynamisengine.literarynlp.revision.Alignment;
import org.dynamisengine.literarynlp.revision.Ledger;
import org.dynamisengine.literarynlp.revision.Premise;
import org.dynamisengine.literarynlp.revision.Topic;
import org.dynamisengine.literarynlp.scope.Projection;
import org.dynamisengine.literarynlp.span.ItemSpan;
import org.dynamisengine.literarynlp.span.QuoteBinder;
import org.dynamisengine.literarynlp.span.QuoteBinding;
import org.dynamisengine.literarynlp.span.TextItem;

/**
 * The author interview (AD-02, INT-03, INT-06): one question at a time over the latest presented
 * assessment. Every move is an author entry in the journal; the agenda is recomputed from the journal,
 * so a restart resumes exactly where the author stopped.
 *
 * <p>Answers keep the author's exact words. A system echo (a proposed reading of the answer) is stored
 * as unconfirmed and never becomes a classification unless the author adopts it. Paraphrases (same
 * topic after alias resolution) and dependents of answered topics are suppressed, uncertain overlaps
 * with settled topics are quarantined, and unrelated questions continue. Closure is keyed by topic, so
 * it survives restarts, new readings, revisions and renames. Only the author reopens.
 */
public final class AuthorInterview {
    /** A skipped question (not asked again for this assessment). */
    public static final String SKIPPED = "question.skipped";
    /** A deferred question (asked again after the others). */
    public static final String DEFERRED = "question.deferred";
    /** The author stopped the interview; the next session resumes. */
    public static final String STOPPED = "interview.stopped";
    /** The author adopted a classification for an earlier free answer. */
    public static final String CLASSIFIED = "answer.classified";
    /** An unsolicited author idea, kept verbatim and unclassified. */
    public static final String IDEA = "author.idea";
    /** Journal kind of the author's verdict on a question or on the interview. */
    public static final String FEEDBACK = "interview.feedback";

    /** The author's verdict, kept for burden measurement (H9); never a quota. */
    public enum Feedback {
        /** The question helped. */
        USEFUL,
        /** The question did not help. */
        NOT_USEFUL,
        /** The question was a nuisance (repetitive, obvious or intrusive). */
        NUISANCE,
        /** A problem the reading should have raised and did not (no question ID). */
        MISSED_PROBLEM
    }

    /**
     * Burden counters (07, H9): instrumented in LIT-002, evaluated against author value in LIT-004.
     * They count; they never set a target number of questions.
     *
     * @param raised      questions in the current assessment
     * @param waiting     questions still waiting (including deferred)
     * @param suppressed  paraphrases, aliases and dependents withheld
     * @param quarantined uncertain overlaps with closed topics
     * @param answered    answers of every kind, including deliberate ambiguity
     * @param unclassified answers the author has not classified
     * @param skipped     skips
     * @param deferred    deferrals
     * @param closed      topic closures
     * @param reopened    reopenings
     * @param stops       interview stops
     * @param ideas       ideas the author volunteered
     * @param notices     change notices recorded
     * @param verdicts    author feedback by kind
     */
    public record Burden(int raised, int waiting, int suppressed, int quarantined, int answered, int unclassified,
                         int skipped, int deferred, int closed, int reopened, int stops, int ideas, int notices,
                         Map<Feedback, Integer> verdicts) {
        /** Copies, in verdict order (F2: a stable iteration order). */
        public Burden {
            Map<Feedback, Integer> v = new java.util.EnumMap<>(Feedback.class);
            v.putAll(Map.copyOf(verdicts));
            verdicts = java.util.Collections.unmodifiableMap(v);
        }
    }

    /** How the author responds (INT-03). */
    public enum Action {
        /** A free answer, unclassified. */
        ANSWER,
        /** Adopts the leading suggestion. */
        CONFIRM,
        /** Adopts another suggestion or gives a different answer. */
        CORRECT,
        /** Rejects every suggestion. */
        REJECT,
        /** Supplies information the question lacked. */
        SUPPLY,
        /** The text is meant to stay open. */
        DELIBERATELY_AMBIGUOUS,
        /** An inconsistency the author intends. */
        INTENTIONAL_INCONSISTENCY
    }

    /** What an answer is about, only ever stated by the author (never inferred). */
    public enum Concerns {
        /** Not stated. */
        UNCLASSIFIED,
        /** What is true in the story world. */
        WORLD_TRUTH,
        /** What a character believes. */
        CHARACTER_BELIEF,
        /** What a reader can infer. */
        READER_INFERENCE,
        /** What the author intends. */
        AUTHOR_INTENT,
        /** A plan for later writing. */
        FUTURE_PLAN,
        /** How something should be depicted. */
        DEPICTION_PREFERENCE
    }

    /**
     * A suggested alternative.
     *
     * @param id          stable ID
     * @param label       wording shown to the author
     * @param consequence what choosing it would mean
     */
    public record Alternative(String id, String label, String consequence) {
    }

    /**
     * A question as asked.
     *
     * @param questionId    reader entry ID
     * @param assessment    assessment ID
     * @param topic         canonical topic
     * @param text          question wording
     * @param quotes        exact quotations
     * @param why           why it is asked
     * @param alternatives  suggested alternatives (the author may answer outside them)
     * @param priority      reader priority (ordinal)
     * @param dependsOn     canonical topics this question depends on
     * @param discoveredAt  journal sequence of the first sealed assessment that raised this topic
     */
    public record Asked(String questionId, String assessment, Topic topic, String text, List<String> quotes, String why,
                        List<Alternative> alternatives, long priority, List<Topic> dependsOn, long discoveredAt) {
        /** Copies. */
        public Asked {
            quotes = List.copyOf(quotes);
            alternatives = List.copyOf(alternatives);
            dependsOn = List.copyOf(dependsOn);
        }
    }

    /**
     * A question not asked, with the reason.
     *
     * @param questionId reader entry ID
     * @param reason     why it is withheld
     */
    public record Withheld(String questionId, String reason) {
    }

    /**
     * What the interview would do next.
     *
     * @param waiting     questions to ask, the first being the current one
     * @param deferred    deferred questions, asked after the waiting ones
     * @param suppressed  paraphrases, settled topics and affected dependents
     * @param quarantined uncertain overlaps with settled topics
     * @param skipped     questions the author skipped
     * @param stopped     true when the last move was a stop
     */
    public record Agenda(List<Asked> waiting, List<Asked> deferred, List<Withheld> suppressed, List<Withheld> quarantined,
                         List<Withheld> skipped, boolean stopped) {
        /** The single current question, if any. */
        public Optional<Asked> current() {
            return !waiting.isEmpty() ? Optional.of(waiting.getFirst())
                    : deferred.isEmpty() ? Optional.empty() : Optional.of(deferred.getFirst());
        }
    }

    /**
     * Everything recorded about a topic: answers in the author's words, adopted and rejected
     * alternatives with their reasons, closure and its reason.
     *
     * @param topic       canonical topic
     * @param discussion  OPEN, CLOSED or REOPENED
     * @param closeReason the latest close reason, or null
     * @param answers     answers recorded for the topic, oldest first
     */
    public record Recall(Topic topic, Ledger.Discussion discussion, String closeReason, List<Answer> answers) {
    }

    /**
     * One recorded answer.
     *
     * @param decision    entry ID
     * @param sequence    journal sequence (time of origin)
     * @param action      an {@link Action} name
     * @param words       the author's exact words
     * @param adopted     the alternative the author adopted, or null when unclassified
     * @param rejected    offered alternatives the author did not adopt (once one was adopted, or all on REJECT)
     * @param echo        the unconfirmed echo, or null
     * @param authority   ACTIVE, SUPERSEDED, REVOKED or UNDONE
     * @param concerns    what the author said the answer concerns
     */
    public record Answer(String decision, long sequence, String action, String words, Alternative adopted,
                         List<Alternative> rejected, String echo, Ledger.Authority authority, Concerns concerns) {
    }

    private final JournalStore store;
    private final Projection projection;
    private final UnaryOperator<String> alias;
    private final SealedAssessment assessment;

    private AuthorInterview(JournalStore store, Projection projection, UnaryOperator<String> alias, SealedAssessment a) {
        this.store = store;
        this.projection = projection;
        this.alias = alias;
        this.assessment = a;
    }

    /**
     * Opens the interview. Refused by the gate unless a complete, current literary assessment has been
     * presented.
     *
     * @param alias maps a subject ID to its canonical identity (identity merges, renames)
     */
    public static Outcome<AuthorInterview> open(JournalStore store, Projection current, UnaryOperator<String> alias) {
        Outcome<SealedAssessment> g = Assessments.gate(store.entries(), current);
        if (g instanceof Outcome.Refused<SealedAssessment> r) {
            return r.as();
        }
        return Outcome.complete(new AuthorInterview(store, current, alias, g.value()));
    }

    /** The assessment this interview is about. */
    public SealedAssessment assessment() {
        return assessment;
    }

    // ------------------------------------------------------------------------------------------- agenda

    private Topic topicOf(Map<String, Object> m) {
        return Topic.fromCanonical(m).canonical(alias);
    }

    @SuppressWarnings("unchecked")
    private Asked asked(RecordedReading.Entry e, Map<TypedDigest, Long> discovered) {
        Topic t = topicOf((Map<String, Object>) e.extra().get("topic"));
        List<Alternative> alts = new ArrayList<>();
        for (Object o : (List<Object>) e.extra().getOrDefault("alternatives", List.of())) {
            Map<String, Object> a = (Map<String, Object>) o;
            alts.add(new Alternative((String) a.get("id"), (String) a.get("label"), (String) a.get("consequence")));
        }
        List<Topic> deps = new ArrayList<>();
        for (Object o : (List<Object>) e.extra().getOrDefault("dependsOn", List.of())) {
            deps.add(topicOf((Map<String, Object>) o));
        }
        Object p = e.extra().get("priority");
        return new Asked(e.id(), assessment.id(), t, e.text(), e.quotes(), (String) e.extra().getOrDefault("why", ""), alts,
                p instanceof Long l ? l : 0L, deps, discovered.getOrDefault(t.key(), -1L));
    }

    /** Discussion and decisions per canonical topic key. */
    private record Settled(Map<TypedDigest, Ledger.Discussion> discussion, Map<TypedDigest, String> closeReasons,
                           Map<TypedDigest, Topic> topics, Set<TypedDigest> decided, Map<String, Ledger.Authority> authority) {
    }

    @SuppressWarnings("unchecked")
    private Settled settled(List<Entry> journal) {
        Ledger.Scan sc = Ledger.scan(journal, alias);
        Map<TypedDigest, Topic> topics = new LinkedHashMap<>(sc.topicByKey());
        Set<TypedDigest> decided = new LinkedHashSet<>();
        sc.decisions().forEach((id, e) -> {
            if (sc.authority().get(id) == Ledger.Authority.ACTIVE) {
                Topic t = topicOf((Map<String, Object>) e.body().get("topic"));
                decided.add(t.key());
                topics.putIfAbsent(t.key(), t);
            }
        });
        return new Settled(sc.topics(), sc.closeReasons(), topics, decided, sc.authority());
    }

    /** Computes the agenda from the journal. */
    @SuppressWarnings("unchecked")
    public Agenda agenda() {
        List<Entry> journal = store.entries();
        Settled st = settled(journal);
        Map<TypedDigest, Long> discovered = new LinkedHashMap<>();
        for (Entry e : journal) {
            if (Assessments.SEALED.equals(e.kind()) && !e.marker()) {
                SealedAssessment a = SealedAssessment.fromCanonical((Map<String, Object>) e.body().get("assessment"));
                for (RecordedReading.Entry q : a.entries()) {
                    if ("question".equals(q.kind()) && q.extra().get("topic") instanceof Map<?, ?> m) {
                        discovered.putIfAbsent(topicOf((Map<String, Object>) m).key(), e.sequence());
                    }
                }
            }
        }
        Set<String> skippedIds = new LinkedHashSet<>();
        Set<String> deferredIds = new LinkedHashSet<>();
        boolean stopped = false;
        for (Entry e : journal) {
            if (e.marker()) {
                continue;
            }
            Object asmt = e.body().get("assessment");
            switch (e.kind()) {
                case SKIPPED -> {
                    if (assessment.id().equals(asmt)) {
                        skippedIds.add((String) e.body().get("question"));
                    }
                }
                case DEFERRED -> {
                    if (assessment.id().equals(asmt)) {
                        deferredIds.add((String) e.body().get("question"));
                    }
                }
                default -> {
                }
            }
            stopped = STOPPED.equals(e.kind()) || stopped && !isMove(e.kind());
        }
        List<Asked> waiting = new ArrayList<>();
        List<Asked> deferred = new ArrayList<>();
        List<Withheld> suppressed = new ArrayList<>();
        List<Withheld> quarantined = new ArrayList<>();
        List<Withheld> skipped = new ArrayList<>();
        Map<TypedDigest, String> askedTopics = new LinkedHashMap<>();
        List<Asked> all = new ArrayList<>();
        for (RecordedReading.Entry q : assessment.entries()) {
            if ("question".equals(q.kind()) && q.extra().get("topic") instanceof Map<?, ?>) {
                all.add(asked(q, discovered));
            }
        }
        all.sort(Comparator.comparingLong(Asked::priority).reversed());
        for (Asked a : all) {
            TypedDigest k = a.topic().key();
            Ledger.Discussion d = st.discussion().getOrDefault(k, Ledger.Discussion.OPEN);
            if (d == Ledger.Discussion.CLOSED) {
                suppressed.add(new Withheld(a.questionId(), "topic closed: " + st.closeReasons().get(k)));
                continue;
            }
            if (st.decided().contains(k) && d != Ledger.Discussion.REOPENED) {
                suppressed.add(new Withheld(a.questionId(), "already answered"));
                continue;
            }
            if (askedTopics.containsKey(k)) {
                suppressed.add(new Withheld(a.questionId(), "paraphrase of " + askedTopics.get(k)));
                continue;
            }
            Topic settledDep = a.dependsOn().stream().filter(t -> isSettled(st, t.key())).findFirst().orElse(null);
            if (settledDep != null) {
                suppressed.add(new Withheld(a.questionId(), "depends on a settled topic (" + settledDep.aspect()
                        + "); a new reading must reconsider it"));
                continue;
            }
            Topic overlap = st.topics().values().stream()
                    .filter(t -> isSettled(st, t.key()) && t.overlapsUncertainly(a.topic())).findFirst().orElse(null);
            if (overlap != null) {
                quarantined.add(new Withheld(a.questionId(), "uncertain overlap with the settled topic " + overlap.subjects()));
                continue;
            }
            askedTopics.put(k, a.questionId());
            if (skippedIds.contains(a.questionId())) {
                skipped.add(new Withheld(a.questionId(), "skipped by the author"));
            } else if (deferredIds.contains(a.questionId())) {
                deferred.add(a);
            } else {
                waiting.add(a);
            }
        }
        return new Agenda(waiting, deferred, suppressed, quarantined, skipped, stopped);
    }

    private static boolean isSettled(Settled st, TypedDigest k) {
        Ledger.Discussion d = st.discussion().getOrDefault(k, Ledger.Discussion.OPEN);
        return d == Ledger.Discussion.CLOSED || st.decided().contains(k) && d != Ledger.Discussion.REOPENED;
    }

    private static boolean isMove(String kind) {
        return Set.of(Ledger.DECISION, SKIPPED, DEFERRED, Ledger.CLOSE, Ledger.REOPEN, CLASSIFIED, IDEA).contains(kind);
    }

    /** The single current question, if any. */
    public Optional<Asked> current() {
        return agenda().current();
    }

    // -------------------------------------------------------------------------------------------- moves

    private Outcome<Asked> requireCurrent(String questionId) {
        Optional<Asked> c = current();
        if (c.isEmpty()) {
            return Outcome.refused(Status.NO_MATCH, "there is no open question");
        }
        if (!c.get().questionId().equals(questionId)) {
            return Outcome.refused(Status.CONFLICT, "one question at a time: the current question is " + c.get().questionId());
        }
        return Outcome.complete(c.get());
    }

    private Outcome<Commit> append(String retryKey, String kind, Map<String, Object> body) throws IOException {
        String refusal = Ledger.admit(store.entries(), kind, body);
        if (refusal != null && !Set.of(SKIPPED, DEFERRED, STOPPED, CLASSIFIED, IDEA, FEEDBACK).contains(kind)) {
            return Outcome.refused(Status.INVALID_INPUT, refusal);
        }
        return store.append(new AppendRequest(retryKey, store.head(), kind, body), Cancellation.NONE);
    }

    private List<Premise> premises(Asked q, String claim) {
        List<TextItem> items = projection.items().stream().map(Projection.Item::text).toList();
        List<Premise> out = new ArrayList<>();
        for (String quote : q.quotes()) {
            Outcome<QuoteBinding> b = QuoteBinder.bind(items, quote, QuoteBinder.Options.NONE);
            if (b instanceof Outcome.Complete<QuoteBinding> c && c.result().status() == QuoteBinding.Kind.EXACT) {
                ItemSpan s = c.result().matches().getFirst();
                TextItem t = items.stream().filter(i -> i.key().equals(s.item())).findFirst().orElseThrow();
                out.add(new Premise(Alignment.Anchor.of(t, s.span()), claim, false));
            }
        }
        return out;
    }

    private Map<String, Object> asked(Asked q) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("question", q.questionId());
        m.put("assessment", q.assessment());
        m.put("why", q.why());
        m.put("discoveredAt", q.discoveredAt());
        List<Object> alts = new ArrayList<>();
        for (Alternative a : q.alternatives()) {
            Map<String, Object> am = new LinkedHashMap<>();
            am.put("id", a.id());
            am.put("label", a.label());
            am.put("consequence", a.consequence());
            alts.add(am);
        }
        m.put("alternatives", alts);
        return m;
    }

    @SuppressWarnings("unchecked")
    private String supersedes(Topic t) {
        Settled st = settled(store.entries());
        String last = null;
        for (Entry e : store.entries()) {
            if (Ledger.DECISION.equals(e.kind()) && !e.marker() && st.authority().get(e.entryId()) == Ledger.Authority.ACTIVE
                    && topicOf((Map<String, Object>) e.body().get("topic")).key().equals(t.key())) {
                last = e.entryId();
            }
        }
        return last;
    }

    /**
     * Answers the current question in the author's exact words.
     *
     * @param words       the exact answer (never rewritten)
     * @param alternative the alternative the author explicitly chose, or null to leave the answer unclassified
     * @param echo        an optional system reading of the answer, stored as unconfirmed
     */
    public Outcome<Commit> answer(String questionId, String words, String alternative, String echo) throws IOException {
        return respond(questionId, Action.ANSWER, words, alternative, Concerns.UNCLASSIFIED, echo);
    }

    /**
     * Responds to the current question (INT-03). The decision covers exactly this question's topic: no
     * other topic is settled by inference.
     *
     * @param action      how the author responds; CONFIRM takes the leading suggestion when none is named
     * @param words       the author's exact words
     * @param alternative the suggestion adopted (CONFIRM, CORRECT), or null
     * @param concerns    what the author says the answer is about; UNCLASSIFIED unless the author states it
     * @param echo        an optional system reading of the answer, stored as unconfirmed
     */
    public Outcome<Commit> respond(String questionId, Action action, String words, String alternative, Concerns concerns,
                                   String echo) throws IOException {
        Outcome<Asked> c = requireCurrent(questionId);
        if (c instanceof Outcome.Refused<Asked> r) {
            return r.as();
        }
        Asked q = c.value();
        String chosen = alternative;
        if (action == Action.CONFIRM && chosen == null && !q.alternatives().isEmpty()) {
            chosen = q.alternatives().getFirst().id();
        }
        if (action == Action.REJECT && chosen != null) {
            return Outcome.refused(Status.INVALID_INPUT, "a rejection adopts no suggestion");
        }
        String pick = chosen;
        if (pick != null && q.alternatives().stream().noneMatch(a -> a.id().equals(pick))) {
            return Outcome.refused(Status.INVALID_INPUT, "no alternative " + pick);
        }
        Map<String, Object> extra = asked(q);
        if (pick != null) {
            extra.put("alternative", pick);
        }
        if (action == Action.REJECT) {
            extra.put("rejectedAll", true);
        }
        if (echo != null) {
            extra.put("echo", Map.of("text", echo, "status", "unconfirmed"));
        }
        Map<String, Object> body = Ledger.decision(q.topic(), action.name(), words,
                (concerns == null ? Concerns.UNCLASSIFIED : concerns).name(), premises(q, words), supersedes(q.topic()),
                extra);
        return append("answer:" + q.assessment() + ":" + q.questionId() + ":" + store.head().sequence(), Ledger.DECISION, body);
    }

    /** Marks the current question as deliberately ambiguous (settles it without resolving it). */
    public Outcome<Commit> ambiguous(String questionId, String note) throws IOException {
        return respond(questionId, Action.DELIBERATELY_AMBIGUOUS, note, null, Concerns.UNCLASSIFIED, null);
    }

    private Outcome<Commit> mark(String questionId, String kind, String reason) throws IOException {
        Outcome<Asked> c = requireCurrent(questionId);
        if (c instanceof Outcome.Refused<Asked> r) {
            return r.as();
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("actor", Ledger.AUTHOR);
        body.put("assessment", assessment.id());
        body.put("question", questionId);
        body.put("reason", reason == null ? "" : reason);
        return append(kind + ":" + assessment.id() + ":" + questionId + ":" + store.head().sequence(), kind, body);
    }

    /** Skips the current question for this assessment. */
    public Outcome<Commit> skip(String questionId) throws IOException {
        return mark(questionId, SKIPPED, null);
    }

    /** Defers the current question until the others have been asked. */
    public Outcome<Commit> defer(String questionId, String reason) throws IOException {
        return mark(questionId, DEFERRED, reason);
    }

    /** Closes the current question's topic: it is not asked again, by paraphrase or under another name. */
    public Outcome<Commit> close(String questionId, String reason) throws IOException {
        Outcome<Asked> c = requireCurrent(questionId);
        if (c instanceof Outcome.Refused<Asked> r) {
            return r.as();
        }
        return closeTopic(c.value().topic(), reason);
    }

    /** Closes a topic the author has already discussed (for example after answering it). */
    public Outcome<Commit> closeTopic(Topic topic, String reason) throws IOException {
        Topic t = topic.canonical(alias);
        return append("close:" + t.key().prefix(24) + ":" + store.head().sequence(), Ledger.CLOSE,
                Ledger.topic(t, Ledger.AUTHOR, reason));
    }

    /** Reopens a topic. Only the author may. */
    public Outcome<Commit> reopen(Topic topic, String actor, String reason) throws IOException {
        Map<String, Object> body = Ledger.topic(topic.canonical(alias), actor, reason);
        String refusal = Ledger.admit(store.entries(), Ledger.REOPEN, body);
        if (refusal != null) {
            return Outcome.refused(Status.INVALID_INPUT, refusal);
        }
        return append("reopen:" + topic.canonical(alias).key().prefix(24) + ":" + store.head().sequence(), Ledger.REOPEN, body);
    }

    /** Stops the interview; the next session resumes at the same question. */
    public Outcome<Commit> stop() throws IOException {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("actor", Ledger.AUTHOR);
        body.put("assessment", assessment.id());
        body.put("at", current().map(Asked::questionId).orElse(""));
        return append("stop:" + assessment.id() + ":" + store.head().sequence(), STOPPED, body);
    }

    /** The author explicitly adopts an alternative for an earlier unclassified answer. */
    public Outcome<Commit> classify(String decisionId, String alternative) throws IOException {
        Entry d = store.entries().stream().filter(e -> e.entryId().equals(decisionId) && Ledger.DECISION.equals(e.kind()))
                .findFirst().orElse(null);
        if (d == null) {
            return Outcome.refused(Status.NO_MATCH, "no decision " + decisionId);
        }
        @SuppressWarnings("unchecked")
        List<Object> alts = (List<Object>) d.body().getOrDefault("alternatives", List.of());
        if (alts.stream().noneMatch(a -> alternative.equals(((Map<?, ?>) a).get("id")))) {
            return Outcome.refused(Status.INVALID_INPUT, "no alternative " + alternative);
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("actor", Ledger.AUTHOR);
        body.put("target", decisionId);
        body.put("alternative", alternative);
        body.put("refs", List.of(decisionId));
        return append("classify:" + decisionId + ":" + store.head().sequence(), CLASSIFIED, body);
    }

    /** Records an unsolicited author idea verbatim; it is neither a question nor a decision. */
    public Outcome<Commit> idea(String words) throws IOException {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("actor", Ledger.AUTHOR);
        body.put("words", words);
        body.put("assessment", assessment.id());
        body.put("status", "UNCLASSIFIED");
        return append("idea:" + assessment.id() + ":" + store.head().sequence(), IDEA, body);
    }

    /**
     * Records the author's verdict on a question of this assessment, or on the interview as a whole
     * ({@code questionId} null, as for {@link Feedback#MISSED_PROBLEM}).
     */
    public Outcome<Commit> feedback(String questionId, Feedback verdict, String words) throws IOException {
        if (questionId != null && questionEntries().stream().noneMatch(q -> q.id().equals(questionId))) {
            return Outcome.refused(Status.INVALID_INPUT, "no question " + questionId + " in this assessment");
        }
        if (verdict == Feedback.MISSED_PROBLEM && questionId != null) {
            return Outcome.refused(Status.INVALID_INPUT, "a missed problem names no question");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("actor", Ledger.AUTHOR);
        body.put("assessment", assessment.id());
        if (questionId != null) {
            body.put("question", questionId);
        }
        body.put("verdict", verdict.name());
        body.put("words", words == null ? "" : words);
        return append("feedback:" + assessment.id() + ":" + store.head().sequence(), FEEDBACK, body);
    }

    private List<RecordedReading.Entry> questionEntries() {
        return assessment.entries().stream().filter(q -> "question".equals(q.kind())).toList();
    }

    /** The burden counters over the journal and the current agenda. */
    public Burden burden() {
        Agenda a = agenda();
        int answered = 0;
        int unclassified = 0;
        int skipped = 0;
        int deferred = 0;
        int closed = 0;
        int reopened = 0;
        int stops = 0;
        int ideas = 0;
        int notices = 0;
        Set<String> classified = new java.util.HashSet<>();
        Map<Feedback, Integer> verdicts = new java.util.EnumMap<>(Feedback.class);
        List<Entry> journal = store.entries();
        for (Entry e : journal) {
            if (CLASSIFIED.equals(e.kind()) && !e.marker()) {
                classified.add((String) e.body().get("target"));
            }
        }
        for (Entry e : journal) {
            if (e.marker()) {
                continue;
            }
            switch (e.kind()) {
                case Ledger.DECISION -> {
                    if (e.body().containsKey("question")) {
                        answered++;
                        if (!e.body().containsKey("alternative") && !classified.contains(e.entryId())
                                && "ANSWER".equals(e.body().get("action"))) {
                            unclassified++;
                        }
                    }
                }
                case SKIPPED -> skipped++;
                case DEFERRED -> deferred++;
                case Ledger.CLOSE -> closed++;
                case Ledger.REOPEN -> reopened++;
                case STOPPED -> stops++;
                case IDEA -> ideas++;
                case Ledger.NOTICE -> notices++;
                case FEEDBACK -> verdicts.merge(Feedback.valueOf((String) e.body().get("verdict")), 1, Integer::sum);
                default -> {
                }
            }
        }
        return new Burden(questionEntries().size(), a.waiting().size() + a.deferred().size(), a.suppressed().size(),
                a.quarantined().size(), answered, unclassified, skipped, deferred, closed, reopened, stops, ideas, notices,
                verdicts);
    }

    // ------------------------------------------------------------------------------------------- recall

    /** Everything recorded about a topic (by any alias), including rejected alternatives and reasons. */
    @SuppressWarnings("unchecked")
    public Recall recall(Topic topic) {
        Topic t = topic.canonical(alias);
        List<Entry> journal = store.entries();
        Settled st = settled(journal);
        Map<String, String> adoptedLater = new LinkedHashMap<>();
        for (Entry e : journal) {
            if (CLASSIFIED.equals(e.kind()) && !e.marker() && Ledger.AUTHOR.equals(e.body().get("actor"))) {
                adoptedLater.put((String) e.body().get("target"), (String) e.body().get("alternative"));
            }
        }
        List<Answer> answers = new ArrayList<>();
        for (Entry e : journal) {
            if (!Ledger.DECISION.equals(e.kind()) || e.marker()
                    || !topicOf((Map<String, Object>) e.body().get("topic")).key().equals(t.key())) {
                continue;
            }
            Map<String, Object> b = e.body();
            List<Alternative> offered = new ArrayList<>();
            for (Object o : (List<Object>) b.getOrDefault("alternatives", List.of())) {
                Map<String, Object> a = (Map<String, Object>) o;
                offered.add(new Alternative((String) a.get("id"), (String) a.get("label"), (String) a.get("consequence")));
            }
            String chosen = adoptedLater.getOrDefault(e.entryId(), (String) b.get("alternative"));
            Alternative adopted = offered.stream().filter(a -> a.id().equals(chosen)).findFirst().orElse(null);
            List<Alternative> rejected = Boolean.TRUE.equals(b.get("rejectedAll")) ? List.copyOf(offered)
                    : adopted == null ? List.of() : offered.stream().filter(a -> !a.id().equals(chosen)).toList();
            Object echo = b.get("echo");
            Concerns concerns;
            try {
                concerns = Concerns.valueOf((String) b.getOrDefault("concerns", "UNCLASSIFIED"));
            } catch (IllegalArgumentException ex) {
                concerns = Concerns.UNCLASSIFIED;
            }
            answers.add(new Answer(e.entryId(), e.sequence(), (String) b.get("action"), (String) b.get("answer"), adopted,
                    rejected, echo instanceof Map<?, ?> m ? (String) m.get("text") : null, st.authority().get(e.entryId()),
                    concerns));
        }
        return new Recall(t, st.discussion().getOrDefault(t.key(), Ledger.Discussion.OPEN), st.closeReasons().get(t.key()),
                answers);
    }
}
