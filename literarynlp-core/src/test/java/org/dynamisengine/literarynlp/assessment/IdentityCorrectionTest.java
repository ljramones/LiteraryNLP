package org.dynamisengine.literarynlp.assessment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.dynamisengine.literarynlp.Fixtures;
import org.dynamisengine.literarynlp.analysis.Analyzer;
import org.dynamisengine.literarynlp.contract.Outcome;
import org.dynamisengine.literarynlp.contract.Status;
import org.dynamisengine.literarynlp.interview.DecisionLog;
import org.dynamisengine.literarynlp.interview.Interview;
import org.dynamisengine.literarynlp.interview.Question;
import org.dynamisengine.literarynlp.journal.AppendRequest;
import org.dynamisengine.literarynlp.journal.Cancellation;
import org.dynamisengine.literarynlp.journal.Commit;
import org.dynamisengine.literarynlp.journal.JournalStore;
import org.dynamisengine.literarynlp.reading.FirstReading;
import org.dynamisengine.literarynlp.revision.Ledger;
import org.dynamisengine.literarynlp.scope.Projection;
import org.dynamisengine.literarynlp.source.Book;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** INT-04 / scenario step 4: disposable preview, confirmation at the expected head, undo, comparison. */
class IdentityCorrectionTest {
    static final String KENJI = "e:ch1.p2:0-10";
    static final String YOUNG_KENJI = "e:ch1.p9:6-11";
    static final String BROTHER = "e:ch1.p6:21-31";
    static final String TOMAS = "e:ch1.p6:89-94";
    static final String FERRYMAN = "e:ch1.p2:86-98";

    static Interview.State base;

    @TempDir
    Path tmp;

    @BeforeAll
    static void read() {
        Book book = Fixtures.devBook();
        base = Interview.state(Analyzer.analyze(book), FirstReading.read(book), Fixtures.devSetting(), DecisionLog.empty());
    }

    private static List<String> changes(Question.Effect e) {
        return e.changes();
    }

    @Test
    void thePreviewIsDisposableAndPredictsTheCommittedChange() throws IOException {
        JournalStore store = JournalStore.open(tmp.resolve("j")).value();
        Interview.State before = IdentityCorrection.apply(base, store.entries());
        IdentityCorrection.Preview p = IdentityCorrection.preview(before, store.head(), "dev", BROTHER, TOMAS, true,
                "Tomas is Edith's brother").value();
        assertFalse(p.effect().changes().isEmpty(), "the preview shows what joining them changes");
        assertTrue(p.unchanged() > 0, "independent evidence is reported as unchanged");
        assertEquals(List.of(), p.conflicts());
        assertEquals(List.of(), store.entries(), "a preview writes nothing");
        assertTrue(IdentityCorrection.noChange(IdentityCorrection.compare(before,
                IdentityCorrection.apply(base, store.entries()))), "nor changes the reading");
        assertEquals(Status.INVALID_INPUT, ((Outcome.Refused<?>) IdentityCorrection.preview(before, store.head(), "dev",
                BROTHER, "e:nobody", true, null)).status());

        assertInstanceOf(Outcome.Refused.class, Assessments.gate(store.entries(),
                Projection.project(OrrKel.snapshot(), org.dynamisengine.literarynlp.scope.Scope.retrospective(
                        OrrKel.snapshot().manifest())).value()), "the interview gate is closed (no reader) ...");
        Outcome<Commit> c = IdentityCorrection.confirm(store, p);
        assertInstanceOf(Outcome.Complete.class, c, "... but a direct correction bypasses only the gate");
        Interview.State after = IdentityCorrection.apply(base, JournalStore.open(tmp.resolve("j")).value().entries());
        assertEquals(changes(p.effect()), changes(IdentityCorrection.compare(before, after)),
                "the committed change is exactly the previewed one");
        assertEquals(1, after.replay().knowledge().identities().size());
    }

    @Test
    void aPreviewOfAnOlderHeadMustBeRepeated() throws IOException {
        JournalStore store = JournalStore.open(tmp.resolve("j")).value();
        IdentityCorrection.Preview stale = IdentityCorrection.preview(IdentityCorrection.apply(base, store.entries()),
                store.head(), "dev", BROTHER, TOMAS, true, null).value();
        store.append(new AppendRequest("concurrent-idea-1", store.head(), AuthorInterview.IDEA,
                Map.of("actor", Ledger.AUTHOR, "words", "meanwhile", "status", "UNCLASSIFIED")), Cancellation.NONE);
        Outcome<Commit> refused = IdentityCorrection.confirm(store, stale);
        assertEquals(Status.CONFLICT, ((Outcome.Refused<Commit>) refused).status(), "the journal moved: preview again");
        IdentityCorrection.Preview fresh = IdentityCorrection.preview(IdentityCorrection.apply(base, store.entries()),
                store.head(), "dev", BROTHER, TOMAS, true, null).value();
        assertInstanceOf(Outcome.Complete.class, IdentityCorrection.confirm(store, fresh));
        Outcome<Commit> again = IdentityCorrection.confirm(store, fresh);
        assertTrue(again.value().replayed(), "a lost reply is retried without a second correction");
        assertEquals(2, store.entries().size());
    }

    @Test
    void undoAppendsACompensatingEntryAndRestoresTheReading() throws IOException {
        JournalStore store = JournalStore.open(tmp.resolve("j")).value();
        IdentityCorrection.Preview p = IdentityCorrection.preview(base, store.head(), "dev", BROTHER, TOMAS, true, null)
                .value();
        String id = IdentityCorrection.confirm(store, p).value().receipt().entryId();
        Interview.State joined = IdentityCorrection.apply(base, store.entries());
        IdentityCorrection.undo(store, id, "too hasty");
        Interview.State undone = IdentityCorrection.apply(base, store.entries());
        assertTrue(IdentityCorrection.noChange(IdentityCorrection.compare(base, undone)), "undo restores the original reading");
        assertEquals(changes(IdentityCorrection.compare(joined, undone)).size(), changes(p.effect()).size(),
                "and the comparison shows each previewed change reversed");
        assertEquals(2, store.entries().size(), "the correction is kept; undo is an appended event");
        assertEquals(Status.INVALID_INPUT, ((Outcome.Refused<Commit>) IdentityCorrection.undo(store, id, "")).status());
    }

    @Test
    void preserveTheNamesakeRejectAnotherSuggestionAndShowContradictions() throws IOException {
        JournalStore store = JournalStore.open(tmp.resolve("j")).value();
        IdentityCorrection.Preview namesake = IdentityCorrection.preview(base, store.head(), "dev", KENJI, YOUNG_KENJI, false,
                "Young Kenji is his grandson, not Kenji Mori.").value();
        String keep = IdentityCorrection.confirm(store, namesake).value().receipt().entryId();
        Interview.State s = IdentityCorrection.apply(base, store.entries());
        IdentityCorrection.Preview reject = IdentityCorrection.preview(s, store.head(), "dev", FERRYMAN, TOMAS, false,
                "The ferryman is not Tomas.").value();
        IdentityCorrection.confirm(store, reject);
        s = IdentityCorrection.apply(base, store.entries());
        assertEquals(2, s.replay().knowledge().identities().size());
        assertTrue(s.replay().knowledge().identities().stream().noneMatch(x -> x.same()), "both kept apart");

        IdentityCorrection.Preview flip = IdentityCorrection.preview(s, store.head(), "dev", YOUNG_KENJI, KENJI, true, null)
                .value();
        assertEquals(1, flip.conflicts().size(), "a contradicting correction shows the earlier decision");
        String flipped = IdentityCorrection.confirm(store, flip).value().receipt().entryId();
        Ledger.Scan sc = Ledger.scan(store.entries(), x -> x);
        assertEquals(Ledger.Authority.SUPERSEDED, sc.authority().get(keep), "the previous answer is preserved, superseded");
        assertEquals(Ledger.Authority.ACTIVE, sc.authority().get(flipped));
        IdentityCorrection.undo(store, flipped, "no, keep them apart");
        assertEquals(Ledger.Authority.ACTIVE, Ledger.scan(store.entries(), x -> x).authority().get(keep),
                "undoing the replacement restores the namesake decision");
    }
}
