package org.dynamisengine.literarynlp.assessment;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.dynamisengine.literarynlp.cast.CastEntity;
import org.dynamisengine.literarynlp.cast.IdentityView;
import org.dynamisengine.literarynlp.cast.MentionLink;
import org.dynamisengine.literarynlp.contract.DigestDomain;
import org.dynamisengine.literarynlp.contract.Outcome;
import org.dynamisengine.literarynlp.contract.Status;
import org.dynamisengine.literarynlp.contract.TypedDigest;
import org.dynamisengine.literarynlp.interview.Decision;
import org.dynamisengine.literarynlp.interview.DecisionLog;
import org.dynamisengine.literarynlp.interview.Interview;
import org.dynamisengine.literarynlp.interview.Question;
import org.dynamisengine.literarynlp.journal.AppendRequest;
import org.dynamisengine.literarynlp.journal.Cancellation;
import org.dynamisengine.literarynlp.journal.Commit;
import org.dynamisengine.literarynlp.journal.Entry;
import org.dynamisengine.literarynlp.journal.Head;
import org.dynamisengine.literarynlp.journal.JournalStore;
import org.dynamisengine.literarynlp.reading.Retrospective;
import org.dynamisengine.literarynlp.revision.Ledger;
import org.dynamisengine.literarynlp.revision.Topic;

/**
 * A direct identity correction (INT-04): the author states that two characters are, or are not, the
 * same person. It bypasses only the interview gate. It still needs a disposable preview, explicit
 * confirmation against the journal head the preview was made from, and can be undone by a
 * compensating entry. The preview reuses the released 0.1.0 replay, so the correction means exactly
 * what an interview answer would.
 */
public final class IdentityCorrection {
    /** Decision action recorded in the journal. */
    public static final String ACTION = "IDENTITY";

    private IdentityCorrection() {
    }

    /**
     * A disposable preview: nothing is written.
     *
     * @param world        universe the topic belongs to
     * @param a            first character ID
     * @param b            second character ID
     * @param same         true for "the same person", false for "different people"
     * @param note         the author's words
     * @param expected     the journal head the preview was computed against
     * @param decision     the equivalent released decision
     * @param effect       direct and transitive changes to the reading
     * @param conflicts    active author decisions the correction contradicts
     * @param unchanged    mentions whose reading does not change (independent evidence kept)
     * @param uncertain    mentions that remain ambiguous or unresolved after the correction
     * @param digest       identity of the preview
     */
    public record Preview(String world, String a, String b, boolean same, String note, Head expected, Decision decision,
                          Question.Effect effect, List<String> conflicts, int unchanged, List<String> uncertain,
                          TypedDigest digest) {
        /** Copies. */
        public Preview {
            conflicts = List.copyOf(conflicts);
            uncertain = List.copyOf(uncertain);
        }
    }

    /** The interview topic a correction settles. */
    public static Topic topic(String world, String a, String b) {
        return new Topic(world, "identity", List.of(a, b), "same person");
    }

    /**
     * Previews a correction on a disposable branch of the state.
     *
     * @param state    the current reading with the journal's corrections applied (see {@link #log})
     * @param expected the journal head the state reflects
     */
    public static Outcome<Preview> preview(Interview.State state, Head expected, String world, String a, String b,
                                           boolean same, String note) {
        CastEntity ea = state.analysis().cast().entity(a).orElse(null);
        CastEntity eb = state.analysis().cast().entity(b).orElse(null);
        if (ea == null || eb == null || a.equals(b)) {
            return Outcome.refused(Status.INVALID_INPUT, "name two different characters of this revision");
        }
        Map<String, String> payload = new LinkedHashMap<>();
        payload.put("a", a);
        payload.put("b", b);
        payload.put("same", Boolean.toString(same));
        Map<String, String> anchors = new LinkedHashMap<>();
        anchors.put(a, ea.firstMention().text());
        anchors.put(b, eb.firstMention().text());
        Decision d = new Decision(state.log().nextId(), state.log().nextSeq(), "direct:identity:" + a + "|" + b,
                Question.Kind.IDENTITY, Decision.Type.CORRECT, "custom", payload, note, List.of(), anchors, null);
        Question.Effect effect = Interview.effect(state, d);
        List<String> conflicts = new ArrayList<>();
        for (IdentityView.Assertion x : state.replay().knowledge().identities()) {
            boolean samePair = x.a().equals(a) && x.b().equals(b) || x.a().equals(b) && x.b().equals(a);
            if (samePair && x.same() != same) {
                conflicts.add("contradicts author decision " + x.reason() + " (" + (x.same() ? "same" : "different") + ")");
            }
        }
        Interview.State next = Interview.state(state.analysis(), state.journals(), state.setting(), state.log().with(d));
        List<String> uncertain = new ArrayList<>();
        for (Map.Entry<String, Retrospective.Referent> e : next.view().mentions().entrySet()) {
            if (e.getValue().status() != MentionLink.Status.LINKED) {
                uncertain.add(e.getKey());
            }
        }
        int unchanged = state.view().mentions().size() - effect.mentions().size();
        Map<String, Object> id = new LinkedHashMap<>();
        id.put("world", world);
        id.put("a", a);
        id.put("b", b);
        id.put("same", same);
        id.put("note", note == null ? "" : note);
        id.put("expected", expected.toCanonical());
        id.put("changes", new ArrayList<Object>(effect.changes()));
        return Outcome.complete(new Preview(world, a, b, same, note, expected, d, effect, conflicts, unchanged, uncertain,
                TypedDigest.ofCanonical(DigestDomain.PREVIEW, id)));
    }

    /**
     * Commits a previewed correction. Refused with CONFLICT when the journal moved since the preview:
     * the author must look at a fresh preview.
     */
    public static Outcome<Commit> confirm(JournalStore store, Preview p) throws IOException {
        Topic t = topic(p.world(), p.a(), p.b());
        String supersedes = null;
        // The request is derived from the journal as the preview saw it, so a retried confirmation is identical.
        List<Entry> seen = store.entries().stream().filter(e -> e.sequence() <= p.expected().sequence()).toList();
        Ledger.Scan sc = Ledger.scan(seen, s -> s);
        for (Map.Entry<String, Entry> e : sc.decisions().entrySet()) {
            if (sc.authority().get(e.getKey()) == Ledger.Authority.ACTIVE
                    && Topic.fromCanonical(topicMap(e.getValue())).key().equals(t.key())) {
                supersedes = e.getKey();
            }
        }
        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("a", p.a());
        extra.put("b", p.b());
        extra.put("same", p.same());
        extra.put("direct", true);
        extra.put("preview", p.digest().wire());
        extra.put("anchors", new LinkedHashMap<String, Object>(p.decision().anchors()));
        extra.put("previewedChanges", new ArrayList<Object>(p.effect().changes()));
        Map<String, Object> body = Ledger.decision(t, ACTION, p.same() ? "same person" : "different people", "AUTHOR_FACT",
                List.of(), supersedes, extra);
        if (p.note() != null) {
            body.put("note", p.note());
        }
        return store.append(new AppendRequest("identity:" + p.digest().prefix(32), p.expected(), Ledger.DECISION, body),
                Cancellation.NONE);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> topicMap(Entry e) {
        return (Map<String, Object>) e.body().get("topic");
    }

    /** Undoes a confirmed correction by appending a compensating entry; the correction itself is kept. */
    public static Outcome<Commit> undo(JournalStore store, String correction, String reason) throws IOException {
        Map<String, Object> body = Ledger.target(correction, reason);
        String refusal = Ledger.admit(store.entries(), Ledger.UNDO, body);
        if (refusal != null) {
            return Outcome.refused(Status.INVALID_INPUT, refusal);
        }
        return store.append(new AppendRequest("undo:" + correction, store.head(), Ledger.UNDO, body), Cancellation.NONE);
    }

    /** The released decision log equivalent to the journal's active identity corrections, in journal order. */
    @SuppressWarnings("unchecked")
    public static DecisionLog log(List<Entry> journal) {
        Ledger.Scan sc = Ledger.scan(journal, s -> s);
        List<Decision> out = new ArrayList<>();
        for (Map.Entry<String, Entry> e : sc.decisions().entrySet()) {
            Map<String, Object> b = e.getValue().body();
            if (!ACTION.equals(b.get("action")) || sc.authority().get(e.getKey()) != Ledger.Authority.ACTIVE) {
                continue;
            }
            Map<String, String> payload = new LinkedHashMap<>();
            payload.put("a", (String) b.get("a"));
            payload.put("b", (String) b.get("b"));
            payload.put("same", Boolean.toString(Boolean.TRUE.equals(b.get("same"))));
            Map<String, String> anchors = new LinkedHashMap<>();
            ((Map<String, Object>) b.getOrDefault("anchors", Map.of())).forEach((k, v) -> anchors.put(k, (String) v));
            int seq = out.size() + 1;
            out.add(new Decision("d" + seq, seq, "direct:identity:" + payload.get("a") + "|" + payload.get("b"),
                    Question.Kind.IDENTITY, Decision.Type.CORRECT, "custom", payload, (String) b.get("note"), List.of(),
                    anchors, null));
        }
        return DecisionLog.of(out);
    }

    /** The reading with the journal's corrections applied. */
    public static Interview.State apply(Interview.State base, List<Entry> journal) {
        return Interview.state(base.analysis(), base.journals(), base.setting(), log(journal));
    }

    /** True when an effect changes no speaker, referent, finding or reinterpretation. */
    public static boolean noChange(Question.Effect e) {
        return e.speakers().isEmpty() && e.mentions().isEmpty() && e.findingsAdded().isEmpty() && e.findingsRemoved().isEmpty()
                && e.reinterpretationsAdded().isEmpty() && e.reinterpretationsRemoved().isEmpty();
    }

    /** What changed between two states (for example before and after a confirmed or undone correction). */
    public static Question.Effect compare(Interview.State before, Interview.State after) {
        return Interview.compare(before, after);
    }
}
