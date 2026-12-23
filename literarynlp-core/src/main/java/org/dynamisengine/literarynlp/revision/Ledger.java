package org.dynamisengine.literarynlp.revision;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import org.dynamisengine.literarynlp.contract.DigestDomain;
import org.dynamisengine.literarynlp.contract.TypedDigest;
import org.dynamisengine.literarynlp.journal.Entry;
import org.dynamisengine.literarynlp.span.TextItem;

/**
 * K10 / REV-03 decision ledger: folds journal entries into decisions with four independent axes.
 * Evidence (current, shifted, moved, edited, deleted, ambiguous) comes from K5 alignment of each
 * premise. Authority (active, superseded, revoked, undone) comes only from author actions. Applicability
 * (applied, stale, suspended) follows evidence: an ambiguous or split anchor or an unresolved subject
 * suspends; a deleted, edited or negated premise, or a moved position-sensitive premise, makes it stale.
 * Discussion (open, closed, reopened) belongs to the topic and changes only by close and author reopen.
 * Editing never changes authority or discussion. Notices are keyed by issue, change and transition.
 */
public final class Ledger {
    /** Entry kinds. */
    public static final String DECISION = "decision";
    /** Revocation. */
    public static final String REVOKE = "decision.revoke";
    /** Undo (a compensating event). */
    public static final String UNDO = "decision.undo";
    /** Topic closure. */
    public static final String CLOSE = "topic.close";
    /** Author-only reopening. */
    public static final String REOPEN = "topic.reopen";
    /** Archive: retained, out of the active view, never deletion. */
    public static final String ARCHIVE = "archive";
    /** A recorded notice. */
    public static final String NOTICE = "notice.changed";
    /** The author declined a proposed rebinding of a decision's premise. */
    public static final String DECLINE = "proposal.declined";
    /** The only actor who may reopen or decide (notices are recorded by the system). */
    public static final String AUTHOR = "author";

    /** Evidence axis. */
    public enum Evidence { CURRENT, SHIFTED, MOVED, EDITED, DELETED, AMBIGUOUS }

    /** Authority axis. */
    public enum Authority { ACTIVE, SUPERSEDED, REVOKED, UNDONE }

    /** Applicability axis. */
    public enum Applicability { APPLIED, STALE, SUSPENDED }

    /** Discussion axis. */
    public enum Discussion { OPEN, CLOSED, REOPENED }

    private static final Pattern NEGATION = Pattern.compile("(?i)\\b(not|never|no|nobody|nothing|neither|nor)\\b|n't\\b");

    /**
     * One decision's state.
     *
     * @param entryId       journal entry
     * @param topic         its topic
     * @param answer        exact answer text
     * @param concerns      classification or UNCLASSIFIED
     * @param evidence      evidence axis
     * @param authority     authority axis
     * @param applicability applicability axis
     * @param discussion    discussion axis (of the topic)
     * @param archived      retention: archived (still held)
     * @param alignments    per-premise alignment
     * @param reasons       explanations
     */
    public record DecisionState(String entryId, Topic topic, String answer, String concerns, Evidence evidence,
                                Authority authority, Applicability applicability, Discussion discussion, boolean archived,
                                List<Alignment.Result> alignments, List<String> reasons, List<Alignment.Candidate> proposals) {
        /** Copies. */
        public DecisionState {
            alignments = List.copyOf(alignments);
            reasons = List.copyOf(reasons);
            proposals = List.copyOf(proposals);
        }
    }

    /**
     * A notice to emit (once per issue, change and transition).
     *
     * @param decision decision entry
     * @param topic    topic
     * @param from     previous applicability
     * @param to       current applicability
     * @param key      deduplication key
     * @param reasons  explanation
     */
    public record Notice(String decision, Topic topic, Applicability from, Applicability to, TypedDigest key,
                         List<String> reasons) {
        /** The journal body that records this notice. */
        public Map<String, Object> body() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("decision", decision);
            m.put("topic", topic.toCanonical());
            m.put("from", from.name());
            m.put("to", to.name());
            m.put("key", key.wire());
            m.put("reasons", new ArrayList<Object>(reasons));
            m.put("refs", List.of(decision));
            return m;
        }
    }

    /**
     * A folded ledger.
     *
     * @param decisions decision states in journal order
     * @param topics    discussion per topic key
     * @param notices   notices not yet recorded in the journal
     */
    public record View(List<DecisionState> decisions, Map<TypedDigest, Discussion> topics, List<Notice> notices) {
        /** The state of one decision. */
        public DecisionState decision(String entryId) {
            return decisions.stream().filter(d -> d.entryId().equals(entryId)).findFirst().orElseThrow();
        }

        /** Discussion of a topic (OPEN when never closed). */
        public Discussion discussion(Topic t) {
            return topics.getOrDefault(t.key(), Discussion.OPEN);
        }
    }

    private Ledger() {
    }

    /** Builds a decision body. */
    public static Map<String, Object> decision(Topic topic, String action, String answer, String concerns,
                                               List<Premise> premises, String supersedes, Map<String, Object> extra) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("schema", "literarynlp.decision.v2");
        m.put("actor", AUTHOR);
        m.put("topic", topic.toCanonical());
        m.put("action", action);
        m.put("answer", answer);
        m.put("concerns", concerns == null ? "UNCLASSIFIED" : concerns);
        List<Object> ps = new ArrayList<>();
        premises.forEach(p -> ps.add(p.toCanonical()));
        m.put("premises", ps);
        if (supersedes != null) {
            m.put("supersedes", supersedes);
            m.put("refs", List.of(supersedes));
        }
        m.putAll(extra);
        return m;
    }

    /** A body naming a target entry. */
    public static Map<String, Object> target(String target, String reason) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("actor", AUTHOR);
        m.put("target", target);
        m.put("reason", reason == null ? "" : reason);
        m.put("refs", List.of(target));
        return m;
    }

    /** A topic close or reopen body. */
    public static Map<String, Object> topic(Topic t, String actor, String reason) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("actor", actor);
        m.put("topic", t.toCanonical());
        m.put("reason", reason == null ? "" : reason);
        return m;
    }

    /**
     * Admission check before appending: reopening is author-only; undo, revoke and archive need a live
     * target. Returns null when admissible, else the reason.
     */
    public static String admit(List<Entry> journal, String kind, Map<String, Object> body) {
        if (NOTICE.equals(kind)) {
            boolean seen = journal.stream().anyMatch(e -> NOTICE.equals(e.kind()) && body.get("key").equals(e.body().get("key")));
            return seen ? "this notice was already recorded" : null;
        }
        Object actor = body.get("actor");
        if (!AUTHOR.equals(actor)) {
            return REOPEN.equals(kind) ? "only the author may reopen a topic" : "only the author may record " + kind;
        }
        if (Set.of(REVOKE, UNDO, ARCHIVE, DECLINE).contains(kind)) {
            String target = (String) body.get("target");
            Entry t = journal.stream().filter(e -> e.entryId().equals(target) && !e.marker()).findFirst().orElse(null);
            if (t == null) {
                return "no entry " + target;
            }
            if ((REVOKE.equals(kind) || DECLINE.equals(kind)) && !DECISION.equals(t.kind())) {
                return REVOKE.equals(kind) ? "only a decision can be revoked" : "only a decision has proposals";
            }
            boolean undone = journal.stream().anyMatch(e -> UNDO.equals(e.kind()) && target.equals(e.body().get("target")));
            if (UNDO.equals(kind) && undone) {
                return "already undone";
            }
        }
        return null;
    }

    /**
     * The authority of every decision and the discussion state of every topic, without aligning
     * premises. Topics are compared after alias resolution, so closure survives renames.
     *
     * @param decisions    decision entries by ID, in journal order
     * @param authority    authority by decision ID
     * @param archived     archived entry IDs
     * @param topics       discussion by canonical topic key
     * @param closeReasons the latest close reason by canonical topic key
     * @param topicByKey   canonical topics seen in close and reopen entries
     * @param lastNotified the applicability last notified per decision
     * @param seenKeys     notice keys already recorded
     */
    public record Scan(Map<String, Entry> decisions, Map<String, Authority> authority, Map<String, Boolean> archived,
                       Map<TypedDigest, Discussion> topics, Map<TypedDigest, String> closeReasons,
                       Map<TypedDigest, Topic> topicByKey, Map<String, Applicability> lastNotified, Set<String> seenKeys,
                       Map<String, Set<String>> declined) {
    }

    /** A stable key for a candidate span (item, revision and bytes). */
    public static String candidateKey(Alignment.Candidate c) {
        return c.item() + "@" + c.revision().wire() + ":" + c.span().start() + "-" + c.span().end();
    }

    /** A body declining a proposed rebinding. */
    public static Map<String, Object> decline(String decision, Alignment.Candidate c, String reason) {
        Map<String, Object> m = target(decision, reason);
        m.put("candidate", candidateKey(c));
        return m;
    }

    /** Scans the journal for authority and discussion (see {@link Scan}). */
    @SuppressWarnings("unchecked")
    public static Scan scan(List<Entry> journal, java.util.function.UnaryOperator<String> alias) {
        Map<String, Entry> decisions = new LinkedHashMap<>();
        Map<String, Authority> authority = new LinkedHashMap<>();
        Map<String, String> revokeTarget = new LinkedHashMap<>();
        Map<String, Boolean> archived = new LinkedHashMap<>();
        Map<TypedDigest, String> closeReasons = new LinkedHashMap<>();
        Map<TypedDigest, Topic> topicByKey = new LinkedHashMap<>();
        Map<String, Set<String>> declined = new LinkedHashMap<>();
        Map<TypedDigest, Discussion> topics = new LinkedHashMap<>();
        Map<String, List<TypedDigest>> closeHistory = new LinkedHashMap<>();
        Map<String, Applicability> lastNotified = new LinkedHashMap<>();
        Set<String> seenKeys = new java.util.HashSet<>();
        for (Entry e : journal) {
            if (e.marker()) {
                continue;
            }
            Map<String, Object> b = e.body();
            switch (e.kind()) {
                case DECISION -> {
                    decisions.put(e.entryId(), e);
                    authority.put(e.entryId(), Authority.ACTIVE);
                    Object sup = b.get("supersedes");
                    if (sup instanceof String s && authority.get(s) == Authority.ACTIVE) {
                        authority.put(s, Authority.SUPERSEDED);
                    }
                }
                case REVOKE -> {
                    String t = (String) b.get("target");
                    if (authority.get(t) == Authority.ACTIVE) {
                        authority.put(t, Authority.REVOKED);
                        revokeTarget.put(e.entryId(), t);
                    }
                }
                case UNDO -> {
                    String t = (String) b.get("target");
                    if (decisions.containsKey(t)) {
                        authority.put(t, Authority.UNDONE);
                        Object sup = decisions.get(t).body().get("supersedes");
                        if (sup instanceof String s && authority.get(s) == Authority.SUPERSEDED) {
                            authority.put(s, Authority.ACTIVE);
                        }
                    } else if (revokeTarget.containsKey(t)) {
                        String d = revokeTarget.get(t);
                        if (authority.get(d) == Authority.REVOKED) {
                            authority.put(d, Authority.ACTIVE);
                        }
                    } else if (closeHistory.containsKey(t)) {
                        TypedDigest k = closeHistory.get(t).getFirst();
                        topics.put(k, Discussion.OPEN);
                    }
                }
                case CLOSE -> {
                    TypedDigest k = Topic.fromCanonical((Map<String, Object>) b.get("topic")).canonical(alias).key();
                    topics.put(k, Discussion.CLOSED);
                    closeHistory.put(e.entryId(), List.of(k));
                    closeReasons.put(k, (String) b.get("reason"));
                    topicByKey.put(k, Topic.fromCanonical((Map<String, Object>) b.get("topic")).canonical(alias));
                }
                case REOPEN -> {
                    if (AUTHOR.equals(b.get("actor"))) {
                        topicByKey.put(Topic.fromCanonical((Map<String, Object>) b.get("topic")).canonical(alias).key(),
                                Topic.fromCanonical((Map<String, Object>) b.get("topic")).canonical(alias));
                        topics.put(Topic.fromCanonical((Map<String, Object>) b.get("topic")).canonical(alias).key(), Discussion.REOPENED);
                    }
                }
                case ARCHIVE -> archived.put((String) b.get("target"), true);
                case DECLINE -> declined.computeIfAbsent((String) b.get("target"), k -> new java.util.HashSet<>())
                        .add((String) b.get("candidate"));
                case NOTICE -> {
                    seenKeys.add((String) b.get("key"));
                    lastNotified.put((String) b.get("decision"), Applicability.valueOf((String) b.get("to")));
                }
                default -> {
                }
            }
        }
        return new Scan(decisions, authority, archived, topics, closeReasons, topicByKey, lastNotified, seenKeys, declined);
    }

    /** Folds the journal against the current items. */
    @SuppressWarnings("unchecked")
    public static View fold(List<Entry> journal, Map<String, TextItem> current, RevisionHistory history,
                            Predicate<String> subjectResolves) {
        Scan sc = scan(journal, java.util.function.UnaryOperator.identity());
        Map<String, Entry> decisions = sc.decisions();
        Map<String, Authority> authority = sc.authority();
        Map<String, Boolean> archived = sc.archived();
        Map<TypedDigest, Discussion> topics = sc.topics();
        Map<String, Applicability> lastNotified = sc.lastNotified();
        Set<String> seenKeys = sc.seenKeys();
        Map<String, Set<String>> declined = sc.declined();
        List<DecisionState> states = new ArrayList<>();
        List<Notice> notices = new ArrayList<>();
        for (Entry e : decisions.values()) {
            Map<String, Object> b = e.body();
            Topic topic = Topic.fromCanonical((Map<String, Object>) b.get("topic"));
            List<Premise> premises = new ArrayList<>();
            for (Object o : (List<Object>) b.getOrDefault("premises", List.of())) {
                premises.add(Premise.fromCanonical((Map<String, Object>) o));
            }
            List<Alignment.Result> aligned = new ArrayList<>();
            List<String> reasons = new ArrayList<>();
            Evidence evidence = Evidence.CURRENT;
            Applicability applicability = Applicability.APPLIED;
            for (Premise p : premises) {
                Alignment.Result r = align(p.anchor(), current, history, reasons);
                aligned.add(r);
                Evidence ev = evidenceOf(r.kind());
                if (ev.ordinal() > evidence.ordinal()) {
                    evidence = ev;
                }
                Applicability ap = applicabilityOf(r, p, reasons);
                if (rank(ap) > rank(applicability)) {
                    applicability = ap;
                }
            }
            for (String s : topic.subjects()) {
                if (!subjectResolves.test(s)) {
                    applicability = Applicability.SUSPENDED;
                    reasons.add("the subject " + s + " is unresolved");
                }
            }
            Discussion discussion = topics.getOrDefault(topic.key(), Discussion.OPEN);
            Authority au = authority.get(e.entryId());
            List<Alignment.Candidate> proposals = new ArrayList<>();
            Set<String> no = declined.getOrDefault(e.entryId(), Set.of());
            for (Alignment.Result r : aligned) {
                if (r.kind() == Alignment.Kind.AMBIGUOUS || r.kind() == Alignment.Kind.SPLIT) {
                    r.candidates().stream().filter(c -> !no.contains(candidateKey(c))).forEach(proposals::add);
                }
            }
            if (!no.isEmpty()) {
                reasons.add(no.size() + " proposed rebinding" + (no.size() == 1 ? " was" : "s were") + " declined by the author");
            }
            states.add(new DecisionState(e.entryId(), topic, (String) b.get("answer"), (String) b.get("concerns"), evidence,
                    au, applicability, discussion, archived.getOrDefault(e.entryId(), false), aligned, reasons, proposals));
            Applicability before = lastNotified.getOrDefault(e.entryId(), Applicability.APPLIED);
            if (au == Authority.ACTIVE && before != applicability) {
                Map<String, Object> change = new LinkedHashMap<>();
                change.put("decision", e.entryId());
                change.put("from", before.name());
                change.put("to", applicability.name());
                List<Object> revs = new ArrayList<>();
                for (Alignment.Result r : aligned) {
                    revs.add(r.candidates().isEmpty() ? "none" : r.candidates().getFirst().revision().wire());
                }
                change.put("change", revs);
                TypedDigest key = TypedDigest.ofCanonical(DigestDomain.NOTICE, change);
                if (!seenKeys.contains(key.wire())) {
                    notices.add(new Notice(e.entryId(), topic, before, applicability, key, reasons));
                }
            }
        }
        return new View(states, topics, notices);
    }

    private static int rank(Applicability a) {
        return switch (a) {
            case APPLIED -> 0;
            case STALE -> 1;
            case SUSPENDED -> 2;
        };
    }

    private static Alignment.Result align(Alignment.Anchor a, Map<String, TextItem> current, RevisionHistory history,
                                          List<String> reasons) {
        TextItem old = history.get(a.revision()).orElse(null);
        if (old == null) {
            reasons.add("the anchored revision is not in history; aligned by quote and context only");
            return Alignment.relocate(a, current);
        }
        List<Map<String, TextItem>> chain = history.lineage();
        int from = -1;
        int to = -1;
        for (int i = 0; i < chain.size(); i++) {
            TextItem t = chain.get(i).get(a.item());
            if (from < 0 && t != null && t.revision().equals(a.revision())) {
                from = i;
            }
            if (from >= 0 && sameRevisions(chain.get(i), current)) {
                to = i;
            }
        }
        if (from < 0 || to <= from + 1) {
            Map<String, TextItem> before = new LinkedHashMap<>();
            before.put(old.key(), old);
            return Alignment.align(a, before, current);
        }
        return Alignment.alignThrough(a, chain.subList(from, to + 1));
    }

    private static boolean sameRevisions(Map<String, TextItem> x, Map<String, TextItem> y) {
        if (!x.keySet().equals(y.keySet())) {
            return false;
        }
        for (Map.Entry<String, TextItem> e : x.entrySet()) {
            if (!e.getValue().revision().equals(y.get(e.getKey()).revision())) {
                return false;
            }
        }
        return true;
    }

    static Evidence evidenceOf(Alignment.Kind k) {
        return switch (k) {
            case SAME -> Evidence.CURRENT;
            case SHIFTED -> Evidence.SHIFTED;
            case MOVED, MERGED -> Evidence.MOVED;
            case EDITED -> Evidence.EDITED;
            case DELETED -> Evidence.DELETED;
            case SPLIT, AMBIGUOUS -> Evidence.AMBIGUOUS;
        };
    }

    private static Applicability applicabilityOf(Alignment.Result r, Premise p, List<String> reasons) {
        switch (r.kind()) {
            case SAME, SHIFTED -> {
                return Applicability.APPLIED;
            }
            case MOVED, MERGED -> {
                if (p.positionSensitive()) {
                    reasons.add("disclosure changed: a position-sensitive premise moved; recompute");
                    return Applicability.STALE;
                }
                reasons.add("moved: the reading position changed, but this premise does not depend on it");
                return Applicability.APPLIED;
            }
            case EDITED -> {
                String was = p.anchor().quote().toLowerCase(Locale.ROOT);
                String now = r.target().orElseThrow().text().toLowerCase(Locale.ROOT);
                if (NEGATION.matcher(was).find() != NEGATION.matcher(now).find()) {
                    reasons.add("the premise was negated or un-negated");
                } else {
                    reasons.add("the premise text or its context changed");
                }
                return Applicability.STALE;
            }
            case DELETED -> {
                reasons.add("the premise was deleted");
                return Applicability.STALE;
            }
            default -> {
                reasons.add("the premise's anchor is ambiguous; application is suspended pending resolution");
                return Applicability.SUSPENDED;
            }
        }
    }
}
