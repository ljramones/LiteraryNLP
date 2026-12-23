package org.dynamisengine.literarynlp.revision;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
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
import org.dynamisengine.literarynlp.span.ByteSpan;
import org.dynamisengine.literarynlp.span.TextItem;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 06 step 5 revision scenario: two textually identical quotes by different speakers; a closed topic about
 * the first; its paragraph split, moved past a reveal, then negated. The topic never transfers to the
 * other speaker, the frozen branch is preserved, disclosure is reported apart from acquisition and each
 * material transition gives one notice even after a retry. Also punctuation, insertion, deletion, a
 * namesake, a repeated anchor, reopening and a declined proposal.
 */
class RevisionScenarioTest {
    static final String ORR = AlignmentTest.ORR;
    static final String KEL = AlignmentTest.KEL;
    static final String Q = AlignmentTest.Q;
    static final String LONG = "Kel stood by the shutter and listened while the water ran under the mill wheel and the wind "
            + "pushed the reeds flat against the bank, and nobody spoke for a long time after that.";
    static final String REVEAL = "The reveal: the rope was never cut.\n";
    static final String ORR_PARA = ORR + " " + LONG;

    @TempDir
    Path tmp;

    JournalStore store;
    RevisionHistory history;
    Map<String, TextItem> v1;
    String orr;
    String disclosure;
    String acquisition;
    String kel;
    Topic orrTopic = topic("speaker", List.of("q-orr-1"), "who speaks the line");
    int keys;

    static Topic topic(String kind, List<String> subjects, String aspect) {
        return new Topic("riverlands", kind, subjects, aspect);
    }

    private String append(String kind, Map<String, Object> body) throws IOException {
        String refusal = Ledger.admit(store.entries(), kind, body);
        if (refusal != null) {
            throw new IllegalStateException(refusal);
        }
        Outcome<Commit> r = store.append(new AppendRequest("scenario-" + ++keys, store.head(), kind, body), Cancellation.NONE);
        return r.value().receipt().entryId();
    }

    private String decide(Topic t, String answer, Alignment.Anchor a, boolean positional) throws IOException {
        return append(Ledger.DECISION, Ledger.decision(t, "CONFIRM", answer, null, List.of(new Premise(a, answer, positional)),
                null, Map.of()));
    }

    /** Records each notice with a retry key derived from its notice key, as a consumer would. */
    private int record(List<Ledger.Notice> notices) throws IOException {
        int written = 0;
        for (Ledger.Notice n : notices) {
            Outcome<Commit> c = store.append(new AppendRequest("notice:" + n.key().prefix(32), store.head(), Ledger.NOTICE,
                    n.body()), Cancellation.NONE);
            written += c.value().replayed() ? 0 : 1;
        }
        return written;
    }

    private Ledger.View fold(Map<String, TextItem> now) {
        return Ledger.fold(store.entries(), now, history, s -> true);
    }

    private static ByteSpan span(Ledger.DecisionState s) {
        return s.alignments().getFirst().target().map(Alignment.Candidate::span).orElse(null);
    }

    private static String item(Ledger.DecisionState s) {
        return s.alignments().getFirst().target().map(Alignment.Candidate::item).orElse(null);
    }

    @BeforeEach
    void decideAndClose() throws IOException {
        store = JournalStore.open(tmp.resolve("j")).value();
        history = new RevisionHistory();
        v1 = AlignmentTest.items("ch1", "Rain fell on the mill.\n" + ORR_PARA + " The ferry left at noon.\n" + KEL + "\n",
                "ch2", REVEAL, "ch3", "Morning came.\n");
        history.commit(v1);
        Alignment.Anchor orrLine = AlignmentTest.anchor(v1.get("ch1"), Q, 0);
        Alignment.Anchor kelLine = AlignmentTest.anchor(v1.get("ch1"), Q, 1);
        orr = decide(orrTopic, "Orr says it", orrLine, false);
        append(Ledger.CLOSE, Ledger.topic(orrTopic, Ledger.AUTHOR, "settled: Orr speaks the first line"));
        disclosure = decide(topic("disclosure", List.of("o:cut-claim"), "disclosed before the reveal"),
                "Readers hear Orr's claim before the reveal", orrLine, true);
        acquisition = decide(topic("acquisition", List.of("o:cut-claim", "r:kel"), "how Kel learns of it"),
                "Kel learns of it by hearing Orr", orrLine, false);
        kel = decide(topic("speaker", List.of("q-kel-1"), "who speaks the line"), "Kel says it", kelLine, false);
    }

    @Test
    void splitMovePastTheRevealThenNegate() throws IOException {
        Ledger.View at1 = fold(v1);
        assertEquals(List.of(), at1.notices());
        ByteSpan kelSpan = span(at1.decision(kel));
        List<Entry> frozen = store.entries();

        Map<String, TextItem> v2 = AlignmentTest.items("ch1", "Rain fell on the mill.\n" + ORR_PARA
                + "\nThe ferry left at noon.\n" + KEL + "\n", "ch2", REVEAL, "ch3", "Morning came.\n");
        history.commit(v2);
        Ledger.View at2 = fold(v2);
        assertEquals(Applicability.APPLIED, at2.decision(orr).applicability(), "a split far from the line keeps it");
        assertEquals(List.of(), at2.notices());

        Map<String, TextItem> v3 = AlignmentTest.items("ch1", "Rain fell on the mill.\nThe ferry left at noon.\n" + KEL + "\n",
                "ch2", REVEAL, "ch3", "Morning came.\n" + ORR_PARA + "\n");
        history.commit(v3);
        Ledger.View at3 = fold(v3);
        Ledger.DecisionState o = at3.decision(orr);
        assertEquals(List.of(Evidence.MOVED, Applicability.APPLIED, Discussion.CLOSED, Authority.ACTIVE),
                List.of(o.evidence(), o.applicability(), o.discussion(), o.authority()));
        assertEquals("ch3", item(o), "the line moved past the reveal");
        Ledger.DecisionState d = at3.decision(disclosure);
        Ledger.DecisionState a = at3.decision(acquisition);
        assertEquals(Applicability.STALE, d.applicability());
        assertTrue(d.reasons().stream().anyMatch(r -> r.startsWith("disclosure changed")), "disclosure is reported ...");
        assertEquals(Applicability.APPLIED, a.applicability(), "... separately from acquisition, which a move cannot change");
        assertTrue(a.reasons().stream().anyMatch(r -> r.startsWith("moved:")));
        assertEquals(List.of(disclosure), at3.notices().stream().map(Ledger.Notice::decision).toList());
        assertEquals(1, record(at3.notices()));
        assertEquals(0, record(at3.notices()), "a retried notice is not written twice");
        assertEquals(List.of(), fold(v3).notices(), "and a refold gives no new notice");

        Map<String, TextItem> v4 = AlignmentTest.items("ch1", "Rain fell on the mill.\nThe ferry left at noon.\n" + KEL + "\n",
                "ch2", REVEAL, "ch3", "Morning came.\n\"It was not cut,\" said Orr. " + LONG + "\n");
        history.commit(v4);
        Ledger.View at4 = fold(v4);
        o = at4.decision(orr);
        assertEquals(List.of(Evidence.EDITED, Applicability.STALE, Discussion.CLOSED, Authority.ACTIVE),
                List.of(o.evidence(), o.applicability(), o.discussion(), o.authority()), "negation never reopens the topic");
        assertTrue(o.reasons().contains("the premise was negated or un-negated"));
        assertEquals("ch3", item(o));
        assertEquals(List.of(Alignment.Kind.SAME, Alignment.Kind.MOVED, Alignment.Kind.EDITED),
                o.alignments().getFirst().lineage().stream().map(Alignment.Step::kind).toList(), "lineage is kept");
        assertEquals(List.of(orr, acquisition), at4.notices().stream().map(Ledger.Notice::decision).toList(),
                "one notice per material transition: the disclosure claim was already stale");
        assertEquals(2, record(at4.notices()));
        assertEquals(0, record(at4.notices()));

        for (Map<String, TextItem> v : List.of(v2, v3, v4)) {
            Ledger.DecisionState k = fold(v).decision(kel);
            assertEquals(Applicability.APPLIED, k.applicability());
            assertEquals("ch1", item(k));
            Ledger.DecisionState os = fold(v).decision(orr);
            assertFalse("ch1".equals(item(os)) && span(os) != null && v.get("ch1").text().substring(
                    v.get("ch1").utf16Range(span(os))[0]).startsWith(KEL), "the topic never transfers to Kel's line");
        }
        assertEquals(kelSpan.end() - kelSpan.start(), span(fold(v4).decision(kel)).end() - span(fold(v4).decision(kel)).start());

        assertEquals(frozen, store.entries().subList(0, frozen.size()), "the earlier journal is preserved");
        Ledger.View replay = Ledger.fold(frozen, v1, history, s -> true);
        assertEquals(List.of(), replay.notices());
        assertTrue(replay.decisions().stream().allMatch(s -> s.applicability() == Applicability.APPLIED
                && s.evidence() == Evidence.CURRENT), "the frozen branch reproduces exactly");

        assertEquals("only the author may reopen a topic",
                Ledger.admit(store.entries(), Ledger.REOPEN, Ledger.topic(orrTopic, "assistant", "")));
        append(Ledger.REOPEN, Ledger.topic(orrTopic, Ledger.AUTHOR, "the negation changes who would say it"));
        assertEquals(Discussion.REOPENED, fold(v4).decision(orr).discussion());
    }

    @Test
    void aRepeatedAnchorSuspendsAndADeclinedProposalIsNotOfferedAgain() throws IOException {
        Map<String, TextItem> rep = AlignmentTest.items("ch1", "Rain fell on the mill.\nThe ferry left at noon.\n" + KEL + "\n",
                "ch2", REVEAL + ORR_PARA + "\n", "ch3", "Morning came.\n" + ORR_PARA + "\n");
        Ledger.DecisionState o = fold(rep).decision(orr);
        assertEquals(Applicability.SUSPENDED, o.applicability());
        assertEquals(List.of("ch2", "ch3"), o.proposals().stream().map(Alignment.Candidate::item).toList());
        append(Ledger.DECLINE, Ledger.decline(orr, o.proposals().getFirst(), "the ch2 copy is a quotation of a letter"));
        Ledger.DecisionState after = fold(rep).decision(orr);
        assertEquals(List.of("ch3"), after.proposals().stream().map(Alignment.Candidate::item).toList());
        assertEquals(Applicability.SUSPENDED, after.applicability(), "declining one proposal does not accept the other");
        assertTrue(after.reasons().contains("1 proposed rebinding was declined by the author"));
        assertTrue(after.proposals().stream().noneMatch(c -> c.text().contains("Kel")));
    }

    @Test
    void punctuationInsertionDeletionAndANamesake() {
        Map<String, TextItem> farPunct = AlignmentTest.items("ch1", "Rain fell on the mill!\n" + ORR_PARA
                + " The ferry left at noon.\n" + KEL + "\n", "ch2", REVEAL, "ch3", "Morning came.\n");
        assertEquals(Applicability.APPLIED, fold(farPunct).decision(orr).applicability(), "punctuation elsewhere");
        Map<String, TextItem> inQuote = AlignmentTest.items("ch1", "Rain fell on the mill.\n\"It was cut!\" said Orr. " + LONG
                + " The ferry left at noon.\n" + KEL + "\n", "ch2", REVEAL, "ch3", "Morning came.\n");
        Ledger.DecisionState p = fold(inQuote).decision(orr);
        assertEquals(List.of(Evidence.EDITED, Applicability.STALE), List.of(p.evidence(), p.applicability()),
                "punctuation inside the premise is an edit to review");
        assertEquals(Applicability.APPLIED, fold(inQuote).decision(kel).applicability());

        Map<String, TextItem> inserted = AlignmentTest.items("ch1", "A gull cried.\nRain fell on the mill.\n" + ORR_PARA
                + " The ferry left at noon.\n" + KEL + "\n", "ch2", REVEAL, "ch3", "Morning came.\n");
        Ledger.View ins = fold(inserted);
        assertEquals(List.of(Evidence.SHIFTED, Applicability.APPLIED),
                List.of(ins.decision(orr).evidence(), ins.decision(orr).applicability()));
        assertEquals(List.of(), ins.notices(), "an insertion before the line is not a material change");

        Map<String, TextItem> deleted = AlignmentTest.items("ch1", "Rain fell on the mill.\n" + KEL + "\n", "ch2", REVEAL,
                "ch3", "Morning came.\n");
        Ledger.DecisionState del = fold(deleted).decision(orr);
        assertTrue(del.applicability() != Applicability.APPLIED);
        assertTrue(del.alignments().getFirst().target().isEmpty(), "never rebound to Kel's identical line");

        Map<String, TextItem> namesake = AlignmentTest.items("ch1", "Rain fell on the mill.\n" + KEL + "\n", "ch2", REVEAL,
                "ch3", "Another Orr, the miller's son, arrived.\n" + ORR + "\n");
        Ledger.DecisionState ns = fold(namesake).decision(orr);
        assertTrue(ns.applicability() == Applicability.SUSPENDED || ns.applicability() == Applicability.STALE);
        assertTrue(ns.alignments().getFirst().target().isEmpty(),
                "an identical line by a new namesake does not inherit the closed topic");
        Map<String, TextItem> namesakeAdded = AlignmentTest.items("ch1", v1.get("ch1").text(), "ch2", REVEAL,
                "ch3", "Another Orr, the miller's son, arrived.\n" + ORR + "\n");
        assertEquals(Applicability.APPLIED, fold(namesakeAdded).decision(orr).applicability(),
                "introducing a namesake leaves the original decision and its closed topic alone");
        assertEquals(Discussion.CLOSED, fold(namesakeAdded).decision(orr).discussion());
        assertFalse(topic("speaker", List.of("q-orr-2"), "who speaks the line").key().equals(orrTopic.key()),
                "the namesake's line is a different topic");
    }
}
