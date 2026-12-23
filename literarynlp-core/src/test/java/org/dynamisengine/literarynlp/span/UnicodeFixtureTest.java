package org.dynamisengine.literarynlp.span;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import org.dynamisengine.literarynlp.contract.Outcome;
import org.dynamisengine.literarynlp.contract.Status;
import org.junit.jupiter.api.Test;

/**
 * Q02 / SRC-02..04 / K3 / H1: the commission's Unicode fixture and every malformed, ambiguous and stale
 * control. Expected encodings are derived by hand from the code charts, not from the code under test.
 */
class UnicodeFixtureTest {

    /** “Rene\u0301e saw 𠮷川 at the gate,” with the escape decoded once. */
    static final String QUOTE = "\u201CRene\u0301e saw \uD842\uDFB7\u5DDD at the gate,\u201D";
    static final String ITEM = "The bell rang twice. " + QUOTE + " said Ines.\nNobody answered.\n" + QUOTE + " said Teo.";
    /** Hand-derived UTF-8 of the quotation. */
    static final String QUOTE_HEX = "e2809c" + "52656e65cc8165" + "20736177" + "20" + "f0a0aeb7" + "e5b79d"
            + "206174207468652067617465" + "2c" + "e2809d";

    static TextItem item(String key, String text) {
        return TextItem.ofText(key, text).value();
    }

    @Test
    void theQuotationHasTheSpecifiedSizeInEveryUnit() {
        assertEquals(QUOTE_HEX, HexFormat.of().formatHex(QUOTE.getBytes(StandardCharsets.UTF_8)));
        assertEquals(new Units(38, 29, 28, 27), Units.of(QUOTE));
    }

    @Test
    void bothOccurrencesHaveTheSpecifiedByteRangesAndDerivedUnits() {
        TextItem t = item("scene-1", ITEM);
        QuoteBinding b = QuoteBinder.bind(List.of(t), QUOTE, QuoteBinder.Options.NONE).value();
        assertEquals(QuoteBinding.Kind.AMBIGUOUS, b.status());
        assertEquals(List.of(new ByteSpan(21, 59), new ByteSpan(88, 126)), b.matches().stream().map(ItemSpan::span).toList());
        assertEquals(List.of(21, 50, 21, 49, 21, 48), units(t, new ByteSpan(21, 59)));
        assertEquals(List.of(79, 108, 78, 106, 77, 104), units(t, new ByteSpan(88, 126)));
        for (ItemSpan s : b.matches()) {
            assertEquals(QUOTE, s.verify(t, true).value());
            assertEquals(QUOTE_HEX, HexFormat.of().formatHex(java.util.Arrays.copyOfRange(t.bytes(), s.span().start(),
                    s.span().end())));
        }
    }

    private static List<Integer> units(TextItem t, ByteSpan s) {
        return List.of(t.utf16At(s.start()), t.utf16At(s.end()), t.codePointAt(s.start()), t.codePointAt(s.end()),
                t.graphemeAt(s.start()), t.graphemeAt(s.end()));
    }

    @Test
    void contextOrExplicitSelectionResolvesTheRepeatedQuotation() {
        TextItem t = item("scene-1", ITEM);
        QuoteBinding teo = QuoteBinder.bind(List.of(t), QUOTE, new QuoteBinder.Options(null, " said Teo.", null)).value();
        assertEquals(QuoteBinding.Kind.EXACT, teo.status());
        assertEquals(QuoteBinding.Provenance.CONTEXT, teo.provenance());
        assertEquals(new ByteSpan(88, 126), teo.span().span());
        QuoteBinding first = QuoteBinder.bind(List.of(t), QUOTE, new QuoteBinder.Options(null, null, 1)).value();
        assertEquals(QuoteBinding.Provenance.EXPLICIT_SELECTION, first.provenance());
        assertEquals(new ByteSpan(21, 59), first.span().span());
        QuoteBinding none = QuoteBinder.bind(List.of(t), QUOTE, new QuoteBinder.Options(null, " said Ada.", null)).value();
        assertEquals(QuoteBinding.Kind.UNBOUND, none.status());
    }

    @Test
    void decomposedCafeBindsOnlyAtWholeCharacters() {
        TextItem t = item("p", "The cafe\u0301 shut.");
        assertEquals(QuoteBinding.Kind.UNBOUND, bind(t, "The cafe").status(), "bare cafe ends inside the last grapheme");
        QuoteBinding exact = bind(t, "The cafe\u0301");
        assertEquals(QuoteBinding.Kind.EXACT, exact.status());
        QuoteBinding composed = bind(t, "The caf\u00E9");
        assertEquals(QuoteBinding.Kind.NORMALIZATION_EQUIVALENT, composed.status());
        assertEquals("The cafe\u0301", composed.display(), "display is the original decomposed bytes");
        assertEquals(new ByteSpan(0, 10), composed.span().span());
        assertFalse(t.isGraphemeBoundary(8), "between e and the combining acute");
        assertTrue(t.isCodePointBoundary(8));
    }

    @Test
    void zwjSequencesFlagsAndCrlfAreSingleCharacters() {
        TextItem fam = item("z", "Fam \uD83D\uDC69\u200D\uD83D\uDC67 end");
        assertEquals(QuoteBinding.Kind.UNBOUND, bind(fam, "Fam \uD83D\uDC69\u200D").status());
        assertEquals(QuoteBinding.Kind.UNBOUND, bind(fam, "Fam \uD83D\uDC69").status());
        assertEquals(QuoteBinding.Kind.EXACT, bind(fam, "Fam \uD83D\uDC69\u200D\uD83D\uDC67").status());
        TextItem flag = item("f", "Flag \uD83C\uDDEF\uD83C\uDDF5 here");
        assertEquals(QuoteBinding.Kind.UNBOUND, bind(flag, "Flag \uD83C\uDDEF").status());
        assertEquals(QuoteBinding.Kind.EXACT, bind(flag, "Flag \uD83C\uDDEF\uD83C\uDDF5").status());
        TextItem crlf = item("c", "One line\r\nTwo line");
        assertArrayEquals("One line\r\nTwo line".getBytes(StandardCharsets.UTF_8), crlf.bytes(), "CRLF preserved");
        Outcome<String> inside = crlf.slice(new ByteSpan(9, 18), true);
        assertEquals(Status.INVALID_INPUT, ((Outcome.Refused<String>) inside).status(), "starts between CR and LF");
        assertEquals(Status.INVALID_INPUT, refused(QuoteBinder.bind(List.of(crlf), "line\r\nTwo", QuoteBinder.Options.NONE)));
        assertEquals(QuoteBinding.Kind.EXACT, bind(crlf, "Two line").status());
    }

    @Test
    void malformedInputAndSplitSurrogatesAreRefused() {
        Outcome<TextItem> bad = TextItem.decode("m", new byte[] {'A', (byte) 0xC3, 0x28});
        assertEquals(Status.INVALID_INPUT, ((Outcome.Refused<TextItem>) bad).status());
        assertTrue(((Outcome.Refused<TextItem>) bad).reason().contains("byte 1"));
        assertEquals(Status.INVALID_INPUT, refused(TextItem.decode("t", new byte[] {'A', (byte) 0xE2, (byte) 0x80})));
        assertEquals(Status.INVALID_INPUT, refused(TextItem.decode("s", new byte[] {(byte) 0xED, (byte) 0xA0, (byte) 0x80})));
        assertEquals(Status.INVALID_INPUT, refused(TextItem.ofText("u", "x\uD800y")));
        TextItem t = item("q", "\uD842\uDFB7 ok");
        assertEquals(Status.INVALID_INPUT, refused(QuoteBinder.bind(List.of(t), "\uD842", QuoteBinder.Options.NONE)));
        assertEquals(Status.INVALID_INPUT, refused(t.slice(new ByteSpan(0, 2), false)), "inside a 4-byte sequence");
        assertEquals(Status.INVALID_INPUT, refused(t.slice(new ByteSpan(0, 99), false)));
    }

    @Test
    void specificationFixtureSecondAIsAmbiguousWhenBare() {
        TextItem t = item("p", "A \uD83C\uDF0A A");
        QuoteBinding b = bind(t, "A");
        assertEquals(QuoteBinding.Kind.AMBIGUOUS, b.status());
        assertEquals(new ByteSpan(7, 8), b.matches().get(1).span());
        assertEquals(5, t.utf16At(7));
        assertEquals(4, t.codePointAt(7));
    }

    @Test
    void reportedOffsetsAreCheckedAndRepairsAndStalenessAreLabelled() {
        TextItem t = item("scene-1", ITEM);
        ItemSpan right = new ItemSpan("scene-1", t.revision(), new ByteSpan(88, 126));
        assertEquals(QuoteBinding.Provenance.REPORTED_OFFSET, QuoteBinder.verifyReported(List.of(t), right, QUOTE).value().provenance());
        ItemSpan wrong = new ItemSpan("scene-1", t.revision(), new ByteSpan(0, 8));
        QuoteBinding repaired = QuoteBinder.verifyReported(List.of(t), wrong, "Nobody answered.").value();
        assertEquals(QuoteBinding.Kind.EXACT, repaired.status());
        assertEquals(QuoteBinding.Provenance.LOCALLY_REPAIRED, repaired.provenance());
        assertTrue(repaired.notes().getFirst().contains("does not hold"));
        QuoteBinding ambiguous = QuoteBinder.verifyReported(List.of(t), wrong, QUOTE).value();
        assertEquals(QuoteBinding.Kind.AMBIGUOUS, ambiguous.status(), "a mismatch never silently picks one of two");
        TextItem revised = item("scene-1", ITEM.replace("Nobody", "No one"));
        QuoteBinding stale = QuoteBinder.verifyReported(List.of(revised), right, QUOTE).value();
        assertEquals(QuoteBinding.Kind.STALE, stale.status());
        assertEquals(QuoteBinding.Kind.STALE, QuoteBinder.recheck(Map.of("scene-1", revised), right, QUOTE).status());
        assertEquals(QuoteBinding.Kind.EXACT, QuoteBinder.recheck(Map.of("scene-1", t), right, QUOTE).status());
        assertEquals(Status.OUT_OF_SCOPE, refused(QuoteBinder.verifyReported(List.of(), right, QUOTE)));
    }

    @Test
    void emptyParagraphsMixedScriptsAndBomArePreserved() {
        TextItem t = item("m", "\u0410\u043D\u044F met \u5B89\u5A1C\n\nand \u0623\u0646\u0627 left.");
        assertEquals(QuoteBinding.Kind.EXACT, bind(t, "\u0410\u043D\u044F met \u5B89\u5A1C").status());
        assertEquals(QuoteBinding.Kind.EXACT, bind(t, "\u0623\u0646\u0627 left.").status());
        assertTrue(t.text().contains("\n\n"));
        byte[] bom = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF, 'H', 'i'};
        TextItem b = TextItem.decode("b", bom).value();
        assertEquals("Hi", b.text());
        assertEquals(3, b.bomLength());
        assertEquals(Status.INVALID_INPUT, refused(b.slice(new ByteSpan(0, 5), true)), "no span inside the BOM");
        assertEquals("Hi", b.slice(new ByteSpan(3, 5), true).value());
        assertEquals(new ByteSpan(3, 5), bind(b, "Hi").span().span());
    }

    @Test
    void noFalseExactQuoteAcrossTheAllowedPassageBoundary() {
        TextItem a = item("a", "She said yes");
        TextItem b = item("b", " and left.");
        assertEquals(QuoteBinding.Kind.UNBOUND, QuoteBinder.bind(List.of(a, b), "yes and", QuoteBinder.Options.NONE).value().status());
        assertEquals(QuoteBinding.Kind.UNBOUND, QuoteBinder.bind(List.of(b), "She said", QuoteBinder.Options.NONE).value().status(),
                "only named, allowed passages are searched");
        assertInstanceOf(Outcome.Complete.class, QuoteBinder.bind(List.of(a), "She said", QuoteBinder.Options.NONE));
    }

    private static QuoteBinding bind(TextItem t, String q) {
        return QuoteBinder.bind(List.of(t), q, QuoteBinder.Options.NONE).value();
    }

    private static Status refused(Outcome<?> o) {
        return ((Outcome.Refused<?>) o).status();
    }
}
