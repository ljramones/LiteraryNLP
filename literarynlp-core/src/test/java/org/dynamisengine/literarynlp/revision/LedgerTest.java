package org.dynamisengine.literarynlp.revision;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.dynamisengine.literarynlp.contract.Outcome;
import org.dynamisengine.literarynlp.journal.AppendRequest;
import org.dynamisengine.literarynlp.journal.Cancellation;
import org.dynamisengine.literarynlp.journal.Commit;
import org.dynamisengine.literarynlp.journal.Entry;
import org.dynamisengine.literarynlp.journal.JournalStore;
import org.dynamisengine.literarynlp.revision.Ledger.Applicability;
import org.dynamisengine.literarynlp.revision.Ledger.Authority;
import org.dynamisengine.literarynlp.revision.Ledger.Discussion;
import org.dynamisengine.literarynlp.revision.Ledger.Evidence;
import org.dynamisengine.literarynlp.span.TextItem;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** K10 / REV-03 / INT-06 / AD-01: four independent axes, author-only reopen, deduplicated notices, revisions. */
class LedgerTest {
    static final String ORR = AlignmentTest.ORR;
    static final String KEL = AlignmentTest.KEL;
    static final String RING = AlignmentTest.RING;
    static final String Q = AlignmentTest.Q;

    @TempDir
    Path tmp;

    JournalStore store;
    RevisionHistory history = new RevisionHistory();
    int keys;

    private String append(String kind, Map<String, Object> body) throws IOException {
        String refusal = Ledger.admit(store.entries(), kind, body);
        if (refusal != null) {
            throw new IllegalStateException(refusal);
        }
        Outcome<Commit> r = store.append(new AppendRequest("ledger-test-" + ++keys, store.head(), kind, body),
                Cancellation.NONE);
        return ((Outcome.Complete<Commit>) r).result().receipt().entryId();
    }

    private Map<String, TextItem> v(String... keyText) {
        Map<String, TextItem> m = AlignmentTest.items(keyText);
        history.addAll(m);
        return m;
    }

    private static Topic speaker(String quoteId) {
        return new Topic("riverlands", "speaker", List.of(quoteId), "who speaks the line");
    }

    private String decide(Topic t, String answer, Alignment.Anchor a, boolean positionSensitive, String supersedes)
            throws IOException {
        return append(Ledger.DECISION, Ledger.decision(t, "CORRECT", answer, null,
                List.of(new Premise(a, answer, positionSensitive)), supersedes, Map.of()));
    }

    private Ledger.View fold(Map<String, TextItem> now) {
        return Ledger.fold(store.entries(), now, history, s -> true);
    }

    @Test
    void editingChangesEvidenceAndApplicabilityButNeverAuthorityOrDiscussion() throws IOException {
        store = JournalStore.open(tmp.resolve("j")).value();
        Map<String, TextItem> v1 = v("ch1", AlignmentTest.V1);
        Topic t = speaker("q-orr");
        String d = decide(t, "Orr says it", AlignmentTest.anchor(v1.get("ch1"), Q, 0), false, null);
        append(Ledger.CLOSE, Ledger.topic(t, Ledger.AUTHOR, "settled"));
        Ledger.View now = fold(v1);
        assertEquals(List.of(), now.notices());
        assertEquals(Discussion.CLOSED, now.discussion(t));
        Map<String, TextItem> v2 = v("ch1", "\"It was not cut,\" said Orr.\n" + KEL + "\n" + RING + "\n");
        Ledger.View after = fold(v2);
        Ledger.DecisionState s = after.decision(d);
        assertEquals(Evidence.EDITED, s.evidence());
        assertEquals(Applicability.STALE, s.applicability());
        assertEquals(Authority.ACTIVE, s.authority(), "editing never changes authority");
        assertEquals(Discussion.CLOSED, s.discussion(), "editing never reopens discussion");
        assertTrue(s.reasons().contains("the premise was negated or un-negated"));
        assertEquals(1, after.notices().size(), "one notice for the material transition");
        append(Ledger.NOTICE, after.notices().getFirst().body());
        assertEquals(List.of(), fold(v2).notices(), "a recorded notice is not repeated");
        Map<String, TextItem> v3 = v("ch1", "Rain.\n\"It was not cut,\" said Orr.\n" + KEL + "\n" + RING + "\n");
        assertEquals(List.of(), fold(v3).notices(), "no notice without a new transition");
    }

    @Test
    void revokeUndoAndSupersedeChangeOnlyAuthority() throws IOException {
        store = JournalStore.open(tmp.resolve("j")).value();
        Map<String, TextItem> v1 = v("ch1", AlignmentTest.V1);
        Alignment.Anchor a = AlignmentTest.anchor(v1.get("ch1"), Q, 0);
        Topic t = speaker("q-orr");
        String d1 = decide(t, "Orr says it", a, false, null);
        String r = append(Ledger.REVOKE, Ledger.target(d1, "second thoughts"));
        assertEquals(Authority.REVOKED, fold(v1).decision(d1).authority());
        append(Ledger.UNDO, Ledger.target(r, "keep it after all"));
        assertEquals(Authority.ACTIVE, fold(v1).decision(d1).authority());
        String d2 = decide(t, "Kel says it", a, false, d1);
        assertEquals(Authority.SUPERSEDED, fold(v1).decision(d1).authority());
        append(Ledger.UNDO, Ledger.target(d2, "no"));
        Ledger.View v = fold(v1);
        assertEquals(Authority.UNDONE, v.decision(d2).authority());
        assertEquals(Authority.ACTIVE, v.decision(d1).authority(), "undoing the successor restores its predecessor");
        assertEquals("already undone", Ledger.admit(store.entries(), Ledger.UNDO, Ledger.target(d2, "")));
        assertEquals(5, store.entries().size(), "undo appends; nothing is rewritten");
    }

    @Test
    void onlyTheAuthorMayReopenAndClosureSurvivesRenamesAndRestarts() throws IOException {
        Path dir = tmp.resolve("j");
        store = JournalStore.open(dir).value();
        Topic t = new Topic("riverlands", "identity", List.of("r:ferryman-1", "r:ash"), "same person");
        append(Ledger.CLOSE, Ledger.topic(t, Ledger.AUTHOR, "they are different"));
        Map<String, Object> byAssistant = Ledger.topic(t, "assistant", "");
        assertEquals("only the author may reopen a topic", Ledger.admit(store.entries(), Ledger.REOPEN, byAssistant));
        store = JournalStore.open(dir).value();
        Topic paraphrase = new Topic("riverlands", "identity", List.of("r:ash", "r:ferryman-1"), "same person");
        assertEquals(t.key(), paraphrase.key(), "subject order and spelling do not matter; stable identities do");
        assertEquals(Discussion.CLOSED, fold(Map.of()).discussion(paraphrase));
        append(Ledger.REOPEN, Ledger.topic(t, Ledger.AUTHOR, "new chapter"));
        assertEquals(Discussion.REOPENED, fold(Map.of()).discussion(t));
        Topic other = new Topic("riverlands", "identity", List.of("r:ferryman-1", "r:ash"), "could she hear");
        assertFalse(other.key().equals(t.key()), "a different aspect is a different topic");
        Topic overlap = new Topic("riverlands", "identity", List.of("r:ferryman-1", "r:tam"), "same person");
        assertTrue(overlap.overlapsUncertainly(t));
    }

    @Test
    void archiveRetainsAndAnUnresolvedSubjectSuspends() throws IOException {
        store = JournalStore.open(tmp.resolve("j")).value();
        Map<String, TextItem> v1 = v("ch1", AlignmentTest.V1);
        String d = decide(speaker("q-orr"), "Orr says it", AlignmentTest.anchor(v1.get("ch1"), Q, 0), false, null);
        append(Ledger.ARCHIVE, Ledger.target(d, "old draft"));
        Ledger.DecisionState s = fold(v1).decision(d);
        assertTrue(s.archived());
        assertEquals(Authority.ACTIVE, s.authority(), "archive is not revocation");
        assertEquals("Orr says it", store.entries().getFirst().body().get("answer"), "archive is not deletion");
        Ledger.DecisionState u = Ledger.fold(store.entries(), v1, history, x -> false).decision(d);
        assertEquals(Applicability.SUSPENDED, u.applicability());
    }

    @Test
    void twoIdenticalQuotesByDifferentSpeakersThroughMoveNegateSplitRepeatAndDeletion() throws IOException {
        store = JournalStore.open(tmp.resolve("j")).value();
        Map<String, TextItem> v1 = v("ch1", AlignmentTest.V1, "ch2", "Later.\n");
        String orr = decide(speaker("q-orr"), "Orr says it", AlignmentTest.anchor(v1.get("ch1"), Q, 0), false, null);
        String kel = decide(speaker("q-kel"), "Kel says it", AlignmentTest.anchor(v1.get("ch1"), Q, 1), false, null);
        Map<String, Map<String, TextItem>> revisions = new LinkedHashMap<>();
        revisions.put("move", v("ch1", KEL + "\n" + ORR + "\n" + RING + "\n", "ch2", "Later.\n"));
        revisions.put("negate", v("ch1", "\"It was not cut,\" said Orr.\n" + KEL + "\n" + RING + "\n", "ch2", "Later.\n"));
        revisions.put("split", v("ch1", "\"It was\ncut,\" said Orr.\n" + KEL + "\n" + RING + "\n", "ch2", "Later.\n"));
        revisions.put("repeat", v("ch1", KEL + "\n" + RING + "\n", "ch2", ORR + "\nLater.\n" + ORR + "\n"));
        revisions.put("delete", v("ch1", KEL + "\n" + RING + "\n", "ch2", "Later.\n"));
        Map<String, List<Object>> expected = Map.of(
                "move", List.of(Evidence.MOVED, Applicability.APPLIED),
                "negate", List.of(Evidence.EDITED, Applicability.STALE),
                "split", List.of(Evidence.AMBIGUOUS, Applicability.SUSPENDED),
                "repeat", List.of(Evidence.AMBIGUOUS, Applicability.SUSPENDED),
                "delete", List.of(Evidence.AMBIGUOUS, Applicability.SUSPENDED));
        for (Map.Entry<String, Map<String, TextItem>> rv : revisions.entrySet()) {
            Ledger.View view = fold(rv.getValue());
            Ledger.DecisionState o = view.decision(orr);
            assertEquals(expected.get(rv.getKey()), List.of(o.evidence(), o.applicability()), rv.getKey());
            Ledger.DecisionState k = view.decision(kel);
            assertTrue(k.applicability() == Applicability.APPLIED, rv.getKey() + ": Kel's line is unaffected");
            if (rv.getKey().equals("delete")) {
                assertTrue(o.alignments().getFirst().target().isEmpty(),
                        "never bound to Kel's line just because it is the only surviving textual match");
            }
        }
    }

    @Test
    void revisedClueKeepsTheDecisionRecomputesThePositionalClaimAndIssuesOneNotice() throws IOException {
        store = JournalStore.open(tmp.resolve("j")).value();
        String clue = "Ada found a frayed rope behind the mill.";
        Map<String, TextItem> v1 = v("ch3", "Rain.\n" + clue + "\n", "ch5", "Nothing yet.\n", "ch9", "The flashback.\n");
        Alignment.Anchor a = AlignmentTest.anchor(v1.get("ch3"), clue, 0);
        Topic keep = new Topic("riverlands", "clue", List.of("o:clue-rope"), "keep the clue");
        String keepIt = append(Ledger.DECISION, Ledger.decision(keep, "CONFIRM", "Keep the rope clue", "AUTHOR_INTENT",
                List.of(new Premise(a, "the rope clue exists", false)), null, Map.of()));
        append(Ledger.CLOSE, Ledger.topic(keep, Ledger.AUTHOR, "decided"));
        Topic inferable = new Topic("riverlands", "reader-inference", List.of("o:clue-rope"), "ending inferable by chapter 5");
        String claim = append(Ledger.DECISION, Ledger.decision(inferable, "CONFIRM",
                "Readers could infer the ending by chapter 5", "READER_INFERENCE",
                List.of(new Premise(a, "the clue is disclosed before chapter 5", true)), null, Map.of()));
        List<Entry> journalBefore = store.entries();
        Map<String, TextItem> v2 = v("ch3", "Rain.\n", "ch5", "Nothing yet.\n", "ch9", "The flashback.\n" + clue + "\n");
        Ledger.View view = fold(v2);
        Ledger.DecisionState k = view.decision(keepIt);
        assertEquals(List.of(Evidence.MOVED, Authority.ACTIVE, Applicability.APPLIED, Discussion.CLOSED),
                List.of(k.evidence(), k.authority(), k.applicability(), k.discussion()), "the decision to keep the clue survives");
        Ledger.DecisionState c = view.decision(claim);
        assertEquals(Applicability.STALE, c.applicability(), "the chapter-5 inference must be recomputed");
        assertEquals("ch9", c.alignments().getFirst().target().orElseThrow().item());
        assertEquals(1, view.notices().size(), "a single material-change notice");
        assertEquals(claim, view.notices().getFirst().decision());
        assertEquals(journalBefore, store.entries(), "the original journal is preserved");
    }

    @Test
    void withoutHistoryAnchorsRelocateByQuoteAndContextOnly() throws IOException {
        store = JournalStore.open(tmp.resolve("j")).value();
        Map<String, TextItem> v1 = AlignmentTest.items("ch1", AlignmentTest.V1);
        String d = decide(speaker("q-orr"), "Orr says it", AlignmentTest.anchor(v1.get("ch1"), Q, 0), false, null);
        Map<String, TextItem> swapped = AlignmentTest.items("ch1", KEL + "\n" + ORR + "\n" + RING + "\n");
        Ledger.DecisionState s = Ledger.fold(store.entries(), swapped, new RevisionHistory(), x -> true).decision(d);
        assertEquals(Evidence.MOVED, s.evidence());
        assertTrue(s.reasons().getFirst().contains("not in history"));
        assertNull(Ledger.admit(store.entries(), Ledger.ARCHIVE, Ledger.target(d, "")));
    }

    @Test
    void anOptionalExtensionMemberSurvivesTheJournalRoundTripAndIsIgnoredByTheFold() throws IOException {
        store = JournalStore.open(tmp.resolve("j")).value();
        Map<String, TextItem> v1 = v("ch1", AlignmentTest.V1);
        Map<String, Object> ext = Map.of("tool", "a later writing app", "colour", "amber");
        String d = append(Ledger.DECISION, Ledger.decision(speaker("q-orr"), "CORRECT", "Orr says it", null,
                List.of(new Premise(AlignmentTest.anchor(v1.get("ch1"), Q, 0), "Orr says it", false)), null,
                Map.of("x-annotation", ext)));
        JournalStore reopened = JournalStore.open(tmp.resolve("j")).value();
        assertEquals(ext, reopened.entries().getFirst().body().get("x-annotation"), "API-01: preserved on round trip");
        Ledger.DecisionState s = Ledger.fold(reopened.entries(), v1, history, x -> true).decision(d);
        assertEquals(List.of(Authority.ACTIVE, Applicability.APPLIED), List.of(s.authority(), s.applicability()),
                "an unknown optional member changes nothing");
    }
}
