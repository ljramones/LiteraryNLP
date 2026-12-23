package org.dynamisengine.literarynlp.revision;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.dynamisengine.literarynlp.contract.Outcome;
import org.dynamisengine.literarynlp.revision.Alignment.Kind;
import org.dynamisengine.literarynlp.span.ByteSpan;
import org.dynamisengine.literarynlp.span.TextItem;
import org.junit.jupiter.api.Test;

/** K5: every alignment kind with candidates, lineage and proof; search alone never transfers a decision. */
class AlignmentTest {
    static final String ORR = "\"It was cut,\" said Orr.";
    static final String KEL = "\"It was cut,\" said Kel.";
    static final String RING = "The ring was copper.";
    static final String V1 = ORR + "\n" + KEL + "\n" + RING + "\n";

    static TextItem item(String key, String text) {
        return ((Outcome.Complete<TextItem>) TextItem.ofText(key, text)).result();
    }

    static Map<String, TextItem> items(String... keyText) {
        Map<String, TextItem> m = new LinkedHashMap<>();
        for (int i = 0; i < keyText.length; i += 2) {
            m.put(keyText[i], item(keyText[i], keyText[i + 1]));
        }
        return m;
    }

    static Alignment.Anchor anchor(TextItem t, String quote, int occurrence) {
        int at = -1;
        for (int i = 0; i <= occurrence; i++) {
            at = t.text().indexOf(quote, at + 1);
        }
        return Alignment.Anchor.of(t, t.spanOfUtf16(at, at + quote.length()));
    }

    static final String Q = "\"It was cut,\"";

    private static Alignment.Result align(String before, String after, int occurrence) {
        Map<String, TextItem> b = items("ch1", before);
        Map<String, TextItem> a = items("ch1", after);
        return Alignment.align(anchor(b.get("ch1"), Q, occurrence), b, a);
    }

    @Test
    void sameAndShiftedCarryByteExactSpansAfterNonAsciiInsertions() {
        assertEquals(Kind.SAME, align(V1, V1, 0).kind());
        assertEquals(Kind.SAME, align(V1, V1 + "Rain.\n", 1).kind());
        String prefix = "Ren\u00e9e \uD842\uDFB7 waited.\n";
        Alignment.Result r = align(V1, prefix + V1, 1);
        assertEquals(Kind.SHIFTED, r.kind());
        int bytes = prefix.getBytes(StandardCharsets.UTF_8).length;
        assertEquals(new ByteSpan(ORR.length() + 1 + bytes, ORR.length() + 1 + bytes + Q.length()),
                r.candidates().getFirst().span());
        assertEquals(1, r.lineage().size());
        assertEquals("unchanged-suffix", r.proof().method());
    }

    @Test
    void identicalQuotesByDifferentSpeakersFollowTheirOwnContextWhenLinesSwap() {
        String swapped = KEL + "\n" + ORR + "\n" + RING + "\n";
        Alignment.Result orr = align(V1, swapped, 0);
        Alignment.Result kel = align(V1, swapped, 1);
        assertEquals(Kind.MOVED, orr.kind(), orr.proof().notes().toString());
        assertEquals(Kind.MOVED, kel.kind());
        int orrAt = swapped.indexOf(ORR);
        assertEquals(new ByteSpan(orrAt, orrAt + Q.length()), orr.target().orElseThrow().span());
        assertEquals(new ByteSpan(0, Q.length()), kel.target().orElseThrow().span());
        assertEquals("quote-and-context", orr.proof().method());
    }

    @Test
    void aNegationIsAnEditNotAMatch() {
        String negated = "\"It was not cut,\" said Orr.\n" + KEL + "\n" + RING + "\n";
        Alignment.Result r = align(V1, negated, 0);
        assertEquals(Kind.EDITED, r.kind());
        assertEquals("\"It was not cut,\"", r.target().orElseThrow().text());
        assertEquals(1, r.lineage().size());
    }

    @Test
    void aParagraphBreakInsideTheAnchorSplitsIt() {
        String split = "\"It was\ncut,\" said Orr.\n" + KEL + "\n" + RING + "\n";
        Alignment.Result r = align(V1, split, 0);
        assertEquals(Kind.SPLIT, r.kind());
        assertEquals(List.of("\"It was", "cut,\""), r.candidates().stream().map(Alignment.Candidate::text).toList());
        assertTrue(r.target().isEmpty(), "a split anchor has no single target");
    }

    @Test
    void aRepeatedAnchorIsAmbiguousAndTheOnlySurvivingTextualMatchIsNotBoundByText() {
        Map<String, TextItem> b = items("ch1", V1, "ch2", "Later.\n");
        Map<String, TextItem> twice = items("ch1", KEL + "\n" + RING + "\n", "ch2", ORR + "\nLater.\n" + ORR + "\n");
        Alignment.Result r = Alignment.align(anchor(b.get("ch1"), Q, 0), b, twice);
        assertEquals(Kind.AMBIGUOUS, r.kind());
        assertEquals(2, r.candidates().size());
        assertTrue(r.proof().notes().getLast().startsWith("repeated anchor"));
        Map<String, TextItem> gone = items("ch1", KEL + "\n" + RING + "\n", "ch2", "Later.\n");
        Alignment.Result s = Alignment.align(anchor(b.get("ch1"), Q, 0), b, gone);
        assertEquals(Kind.AMBIGUOUS, s.kind(), "Kel's identical quote is the only surviving textual match");
        assertEquals("text-only", s.proof().method());
        assertTrue(s.lineage().isEmpty());
    }

    @Test
    void deletedWhenNeitherTextNorContextSurvives() {
        Alignment.Result r = align(V1, RING + "\n", 0);
        assertEquals(Kind.DELETED, r.kind());
        assertTrue(r.candidates().isEmpty());
    }

    @Test
    void aSpeakerChangeInPlaceIsAnEditOfContext() {
        String changed = "\"It was cut,\" said Wren.\n" + KEL + "\n" + RING + "\n";
        Alignment.Result r = align(V1, changed, 0);
        assertEquals(Kind.EDITED, r.kind());
        assertTrue(r.proof().notes().getLast().contains("paragraph context changed"));
    }

    @Test
    void anchorsFromSeparateParagraphsJoinedIntoOneAreMerged() {
        Map<String, TextItem> b = items("ch1", "Ada came.\nWren left.\n");
        Map<String, TextItem> a = items("ch1", "Ada came. Wren left.\n");
        List<Alignment.Result> rs = Alignment.alignAll(List.of(anchor(b.get("ch1"), "Ada came.", 0),
                anchor(b.get("ch1"), "Wren left.", 0)), b, a);
        assertEquals(List.of(Kind.MERGED, Kind.MERGED), rs.stream().map(Alignment.Result::kind).toList());
        assertEquals("Wren left.", rs.get(1).target().orElseThrow().text());
    }

    @Test
    void aMovedParagraphAcrossItemsKeepsLineage() {
        Map<String, TextItem> b = items("ch3", "Rain.\n" + ORR + "\n", "ch9", "Night.\n");
        Map<String, TextItem> a = items("ch3", "Rain.\n", "ch9", "Night.\n" + ORR + "\n");
        Alignment.Result r = Alignment.align(anchor(b.get("ch3"), Q, 0), b, a);
        assertEquals(Kind.MOVED, r.kind());
        assertEquals("ch9", r.target().orElseThrow().item());
        assertEquals("ch3", r.lineage().getFirst().from().item());
    }

    @Test
    void anAnchorDividedBetweenTwoItemsIsSplit() {
        Map<String, TextItem> b = items("ch1", ORR + "\n");
        Map<String, TextItem> a = items("ch1", "\"It was", "ch1b", "cut,\" said Orr.\n");
        Alignment.Result r = Alignment.align(anchor(b.get("ch1"), Q, 0), b, a);
        assertEquals(Kind.SPLIT, r.kind());
        assertEquals(List.of("ch1", "ch1b"), r.candidates().stream().map(Alignment.Candidate::item).toList());
    }

    @Test
    void anAnchorMustBelongToTheOldRevision() {
        Map<String, TextItem> b = items("ch1", V1);
        Alignment.Anchor stale = anchor(item("ch1", "other text " + Q), Q, 0);
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class, () -> Alignment.align(stale, b, b));
    }
}
