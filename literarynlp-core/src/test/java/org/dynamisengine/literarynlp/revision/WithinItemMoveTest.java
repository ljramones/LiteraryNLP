package org.dynamisengine.literarynlp.revision;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.dynamisengine.literarynlp.journal.AppendRequest;
import org.dynamisengine.literarynlp.journal.Cancellation;
import org.dynamisengine.literarynlp.journal.Commit;
import org.dynamisengine.literarynlp.journal.JournalStore;
import org.dynamisengine.literarynlp.contract.Outcome;
import org.dynamisengine.literarynlp.revision.Alignment.Kind;
import org.dynamisengine.literarynlp.revision.Ledger.Applicability;
import org.dynamisengine.literarynlp.revision.Ledger.Authority;
import org.dynamisengine.literarynlp.revision.Ledger.Discussion;
import org.dynamisengine.literarynlp.revision.Ledger.Evidence;
import org.dynamisengine.literarynlp.span.ByteSpan;
import org.dynamisengine.literarynlp.span.TextItem;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * LIT-002A, from LIT-R01 finding D2 (case R11): a paragraph moved intact within its own item is MOVED, as
 * a move across items already was. On the LIT-002 handoff the token diff at the old position classified
 * a move to the end of the item as EDITED and a move to its start as SPLIT, so a sound decision went
 * stale and raised a notice. A move is accepted only when the anchor's exact quote with its paragraph
 * context occurs exactly once in the new revision, the old revision held it only at the anchor, and the
 * old position no longer holds the anchored text: duplicates stay AMBIGUOUS or EDITED, never MOVED.
 *
 * <p>The texts are those of the frozen LIT-R01 fixture R11 (invented, public-development material).
 */
class WithinItemMoveTest {
    static final String KEY = "Sefa Ingold kept the only key to the salt store.";
    static final String PREMISE = "Nobody else had been inside the salt store since the flood.";
    static final String NEGATED = "Somebody else had been inside the salt store since the flood.";
    static final String LOSS = "In spring, half the salt was gone.";
    static final String V1 = KEY + "\n" + PREMISE + "\n" + LOSS + "\n";

    private static Alignment.Result align(String before, String after, int occurrence) {
        Map<String, TextItem> b = AlignmentTest.items("c1", before);
        Map<String, TextItem> a = AlignmentTest.items("c1", after);
        return Alignment.align(AlignmentTest.anchor(b.get("c1"), PREMISE, occurrence), b, a);
    }

    private static ByteSpan at(String text, String quote, int occurrence) {
        int i = -1;
        for (int k = 0; k <= occurrence; k++) {
            i = text.indexOf(quote, i + 1);
        }
        TextItem t = AlignmentTest.item("c1", text);
        return t.spanOfUtf16(i, i + quote.length());
    }

    // ---------------------------------------------------------------------------- the moves themselves

    @Test
    void r11AMovedToTheEndOfTheSameItemIsMoved() {
        String v2 = KEY + "\n" + LOSS + "\n" + PREMISE + "\n";
        Alignment.Result r = align(V1, v2, 0);
        assertEquals(Kind.MOVED, r.kind(), r.proof().toString());
        assertEquals(at(v2, PREMISE, 0), r.target().orElseThrow().span());
        assertEquals("quote-and-context", r.proof().method());
        assertEquals(1, r.lineage().size());
        assertEquals("c1", r.lineage().getFirst().from().item());
        assertEquals(Kind.MOVED, r.lineage().getFirst().kind());
    }

    @Test
    void movedToTheStartOfTheSameItemIsMoved() {
        String v2 = PREMISE + "\n" + KEY + "\n" + LOSS + "\n";
        Alignment.Result r = align(V1, v2, 0);
        assertEquals(Kind.MOVED, r.kind(), r.proof().toString());
        assertEquals(at(v2, PREMISE, 0), r.target().orElseThrow().span());
    }

    @Test
    void anInsertionBeforeTheParagraphIsStillShifted() {
        Alignment.Result r = align(V1, KEY + "\nThe tide came in.\n" + PREMISE + "\n" + LOSS + "\n", 0);
        assertEquals(Kind.SHIFTED, r.kind());
    }

    @Test
    void theExistingCrossItemMoveIsUnchanged() {
        Map<String, TextItem> b = AlignmentTest.items("c1", V1, "c2", "Winter.\n");
        Map<String, TextItem> a = AlignmentTest.items("c1", KEY + "\n" + LOSS + "\n", "c2", "Winter.\n" + PREMISE + "\n");
        Alignment.Result r = Alignment.align(AlignmentTest.anchor(b.get("c1"), PREMISE, 0), b, a);
        assertEquals(Kind.MOVED, r.kind());
        assertEquals("c2", r.target().orElseThrow().item());
    }

    // ------------------------------------------------------------------------------- negative controls

    @Test
    void r11BNegationInPlaceIsStillEdited() {
        Alignment.Result r = align(V1, KEY + "\n" + NEGATED + "\n" + LOSS + "\n", 0);
        assertEquals(Kind.EDITED, r.kind());
    }

    @Test
    void aMovedAndNegatedParagraphIsNotMoved() {
        Alignment.Result r = align(V1, KEY + "\n" + LOSS + "\n" + NEGATED + "\n", 0);
        assertFalse(Set.of(Kind.SAME, Kind.SHIFTED, Kind.MOVED).contains(r.kind()), r.kind() + " " + r.proof());
    }

    @Test
    void aMoveThatChangesTheParagraphContextIsNotMoved() {
        // The sentence moves into the last paragraph, so its paragraph context is no longer the anchor's.
        Alignment.Result r = align(V1, KEY + "\n" + LOSS + " " + PREMISE + "\n", 0);
        assertFalse(Set.of(Kind.SAME, Kind.SHIFTED, Kind.MOVED).contains(r.kind()), r.kind() + " " + r.proof());
    }

    @Test
    void twoIdenticalParagraphsAfterAMoveAreAmbiguous() {
        // The premise moves to the end and an identical paragraph appears at the start: no single target.
        Alignment.Result r = align(V1, PREMISE + "\n" + KEY + "\n" + LOSS + "\n" + PREMISE + "\n", 0);
        assertEquals(Kind.AMBIGUOUS, r.kind(), r.proof().toString());
        assertEquals(2, r.candidates().size());
        assertTrue(r.lineage().isEmpty(), "an ambiguous result transfers nothing");
    }

    @Test
    void editingOneOfTwoIdenticalParagraphsNeverMovesTheDecisionToTheOther() {
        // The old revision already held the premise twice; the anchored one is negated, the other is untouched.
        String v1 = KEY + "\n" + PREMISE + "\n" + LOSS + "\n" + PREMISE + "\n";
        Alignment.Result r = align(v1, KEY + "\n" + NEGATED + "\n" + LOSS + "\n" + PREMISE + "\n", 0);
        assertFalse(Set.of(Kind.SAME, Kind.SHIFTED, Kind.MOVED).contains(r.kind()), r.kind() + " " + r.proof());
        // And moving one of two identical paragraphs cannot say which one moved.
        Alignment.Result m = align(v1, KEY + "\n" + LOSS + "\n" + PREMISE + "\n" + PREMISE + "\n", 0);
        assertFalse(Set.of(Kind.SAME, Kind.SHIFTED, Kind.MOVED).contains(m.kind()), m.kind() + " " + m.proof());
    }

    @Test
    void anEditInPlaceWithAFreshCopyElsewhereIsNotAMove() {
        // The anchored paragraph is negated where it stood and an exact copy is added at the end: the old
        // position still holds the (edited) anchored text, so this is an edit, not a move.
        Alignment.Result r = align(V1, KEY + "\n" + NEGATED + "\n" + LOSS + "\n" + PREMISE + "\n", 0);
        assertFalse(Set.of(Kind.SAME, Kind.SHIFTED, Kind.MOVED).contains(r.kind()), r.kind() + " " + r.proof());
    }

    @Test
    void aContextChangeInPlaceDoesNotJumpToAPreExistingTwin() {
        // Before: the premise is in c1 and, with the same (empty) paragraph context, in c2. After: c1's copy
        // gains a lead-in, so its context changed. The unchanged twin in c2 was already there and is not it.
        Map<String, TextItem> b = AlignmentTest.items("c1", V1, "c2", PREMISE + "\n");
        Map<String, TextItem> a = AlignmentTest.items("c1", KEY + "\nThen: " + PREMISE + "\n" + LOSS + "\n", "c2", PREMISE + "\n");
        Alignment.Result r = Alignment.align(AlignmentTest.anchor(b.get("c1"), PREMISE, 0), b, a);
        assertFalse(r.kind() == Kind.MOVED && r.target().map(c -> c.item().equals("c2")).orElse(false),
                "the decision must not transfer to the pre-existing twin: " + r.kind() + " " + r.proof());
    }

    // ------------------------------------------------------------------------- the ledger (R11 A and B)

    @TempDir
    Path tmp;

    private JournalStore store;
    private int keys;

    private String append(String kind, Map<String, Object> body) throws IOException {
        Outcome<Commit> c = store.append(new AppendRequest("r11-entry-" + ++keys, store.head(), kind, body), Cancellation.NONE);
        return c.value().receipt().entryId();
    }

    @Test
    void r11TheDecisionSurvivesAnIntactMoveAndGoesStaleOnlyWhenNegated() throws IOException {
        for (String variant : List.of("A", "B")) {
            store = JournalStore.open(tmp.resolve("r11-" + variant)).value();
            RevisionHistory history = new RevisionHistory();
            Map<String, TextItem> v1 = AlignmentTest.items("c1", V1);
            history.commit(v1);
            Topic topic = new Topic("r01-world", "culprit", List.of("salt-store-loss"),
                    "could anyone besides Sefa have taken the salt");
            Alignment.Anchor premise = AlignmentTest.anchor(v1.get("c1"), PREMISE, 0);
            String decision = append(Ledger.DECISION, Ledger.decision(topic, "CONFIRM",
                    "No. Only Sefa could have taken it. I am closing this question.", null,
                    List.of(new Premise(premise, "nobody else entered the salt store", false)), null, Map.of()));
            append(Ledger.CLOSE, Ledger.topic(topic, Ledger.AUTHOR, "author closed"));

            Map<String, TextItem> v2 = AlignmentTest.items("c1", variant.equals("A")
                    ? KEY + "\n" + LOSS + "\n" + PREMISE + "\n"
                    : KEY + "\n" + NEGATED + "\n" + LOSS + "\n");
            history.commit(v2);
            Ledger.View view = Ledger.fold(store.entries(), v2, history, s -> true);
            Ledger.DecisionState d = view.decision(decision);
            assertEquals(Discussion.CLOSED, d.discussion(), variant);
            assertEquals(Authority.ACTIVE, d.authority(), variant);
            if (variant.equals("A")) {
                assertEquals(Evidence.MOVED, d.evidence());
                assertEquals(Applicability.APPLIED, d.applicability());
                assertEquals(List.of(), view.notices(), "an intact move raises no notice");
            } else {
                assertEquals(Evidence.EDITED, d.evidence());
                assertEquals(Applicability.STALE, d.applicability());
                assertEquals(1, view.notices().size(), "the negation raises exactly one notice");
            }
            // A refold on the same text gives the same state and no further notice once recorded.
            for (Ledger.Notice n : view.notices()) {
                append(Ledger.NOTICE, n.body());
            }
            Ledger.View again = Ledger.fold(store.entries(), v2, history, s -> true);
            assertEquals(List.of(), again.notices(), variant);
            assertEquals(d.evidence(), again.decision(decision).evidence());
        }
    }
    @Test
    void knownLimitationForLit003ARewordedAspectOpensANewTopic() throws IOException {
        // R11-O6 (INT-06), carried into LIT-003: closure holds for a structurally identical topic, and a reworded
        // aspect of the same question is a new, open topic. LIT-003's question producer must emit a canonical
        // aspect (or the ledger must match reworded aspects) before closure can be claimed for paraphrases.
        store = JournalStore.open(tmp.resolve("r11-o6")).value();
        RevisionHistory history = new RevisionHistory();
        Map<String, TextItem> v1 = AlignmentTest.items("c1", V1);
        history.commit(v1);
        Topic asked = new Topic("r01-world", "culprit", List.of("salt-store-loss"), "could anyone besides Sefa have taken the salt");
        append(Ledger.CLOSE, Ledger.topic(asked, Ledger.AUTHOR, "author closed"));
        Ledger.View view = Ledger.fold(store.entries(), v1, history, s -> true);
        Topic same = new Topic("r01-world", "culprit", List.of("salt-store-loss"), "could anyone besides Sefa have taken the salt");
        Topic reworded = new Topic("r01-world", "culprit", List.of("salt-store-loss"),
                "did someone other than Sefa get into the salt store");
        assertEquals(Discussion.CLOSED, view.discussion(same));
        assertEquals(Discussion.OPEN, view.discussion(reworded), "0.2.0: a reworded aspect is a new topic");
        assertFalse(asked.overlapsUncertainly(reworded));
    }
}
