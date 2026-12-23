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
     * @param sequence    journal sequence
     * @param action      ANSWER or DELIBERATELY_AMBIGUOUS
     * @param words       the author's exact words
     * @param adopted     the alternative the author adopted, or null when unclassified
     * @param rejected    offered alternatives the author did not adopt (only once one was adopted)
     * @param echo        the unconfirmed echo, or null
     * @param authority   ACTIVE, SUPERSEDED, REVOKED or UNDONE
     */
    public record Answer(String decision, long sequence, String action, String words, Alternative adopted,
                         List<Alternative> rejected, String echo, Ledger.Authority authority) {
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
        if (refusal != null && !Set.of(SKIPPED, DEFERRED, STOPPED, CLASSIFIED, IDEA).contains(kind)) {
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
        Outcome<Asked> c = requireCurrent(questionId);
        if (c instanceof Outcome.Refused<Asked> r) {
            return r.as();
        }
        Asked q = c.value();
        if (alternative != null && q.alternatives().stream().noneMatch(a -> a.id().equals(alternative))) {
            return Outcome.refused(Status.INVALID_INPUT, "no alternative " + alternative);
        }
        Map<String, Object> extra = asked(q);
        if (alternative != null) {
            extra.put("alternative", alternative);
        }
        if (echo != null) {
            extra.put("echo", Map.of("text", echo, "status", "unconfirmed"));
        }
        Map<String, Object> body = Ledger.decision(q.topic(), "ANSWER", words, null, premises(q, words), supersedes(q.topic()),
                extra);
        return append("answer:" + q.assessment() + ":" + q.questionId() + ":" + store.head().sequence(), Ledger.DECISION, body);
    }

    /** Marks the current question as deliberately ambiguous (settles it without resolving it). */
    public Outcome<Commit> ambiguous(String questionId, String note) throws IOException {
        Outcome<Asked> c = requireCurrent(questionId);
        if (c instanceof Outcome.Refused<Asked> r) {
            return r.as();
        }
        Asked q = c.value();
        Map<String, Object> body = Ledger.decision(q.topic(), "DELIBERATELY_AMBIGUOUS", note, null, premises(q, note),
                supersedes(q.topic()), asked(q));
        return append("ambiguous:" + q.assessment() + ":" + q.questionId() + ":" + store.head().sequence(),
                Ledger.DECISION, body);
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
        return append("close:" + c.value().topic().key().prefix(24) + ":" + store.head().sequence(), Ledger.CLOSE,
                Ledger.topic(c.value().topic(), Ledger.AUTHOR, reason));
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
            List<Alternative> rejected = adopted == null ? List.of()
                    : offered.stream().filter(a -> !a.id().equals(chosen)).toList();
            Object echo = b.get("echo");
            answers.add(new Answer(e.entryId(), e.sequence(), (String) b.get("action"), (String) b.get("answer"), adopted,
                    rejected, echo instanceof Map<?, ?> m ? (String) m.get("text") : null, st.authority().get(e.entryId())));
        }
        return new Recall(t, st.discussion().getOrDefault(t.key(), Ledger.Discussion.OPEN), st.closeReasons().get(t.key()),
                answers);
    }
}
