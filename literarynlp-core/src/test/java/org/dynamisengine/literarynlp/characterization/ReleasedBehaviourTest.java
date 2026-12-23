package org.dynamisengine.literarynlp.characterization;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.dynamisengine.literarynlp.analysis.Analysis;
import org.dynamisengine.literarynlp.analysis.Analyzer;
import org.dynamisengine.literarynlp.cast.Mention;
import org.dynamisengine.literarynlp.interview.Decision;
import org.dynamisengine.literarynlp.interview.DecisionLog;
import org.dynamisengine.literarynlp.interview.Question;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.reading.FirstReading;
import org.dynamisengine.literarynlp.reading.Journal;
import org.dynamisengine.literarynlp.source.Book;
import org.dynamisengine.literarynlp.source.Citation;
import org.dynamisengine.literarynlp.source.Citations;
import org.dynamisengine.literarynlp.source.PlainTextBook;
import org.dynamisengine.literarynlp.source.QuoteLocator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * LIT-002 step 1: pins what the released 0.1.0 library actually does, before any 0.2.0 change. Each
 * test records observed behaviour, including the gaps that 0.2.0 must close through new contracts
 * (they are listed in {@code docs/lit-002/CHARACTERIZATION.md}). These tests must keep passing: the
 * 0.1.0 API stays available and unchanged in 0.2.0, and the new contracts live beside it.
 */
class ReleasedBehaviourTest {

    private static final String STORY = "# One\n\nMara Vell met Tobin at the gate. \"Come,\" said Mara.\n\n"
            + "# Two\n\nTobin left. Mara stayed.\n";

    private static Book story() {
        return PlainTextBook.parse(STORY, "probe", "Secret Title");
    }

    @Test
    void aFirstReadingJournalIsTheAnalysisOfAPrefixBook() {
        Book book = story();
        Journal viaReader = FirstReading.journalAt(book, 1);
        Journal direct = Journal.of(1, Analyzer.analyze(book.prefix(1)));
        assertEquals(Json.write(direct.toJson()), Json.write(viaReader.toJson()));
    }

    @Test
    void aPrefixBookKeepsTheWholeWorksTitleAndDocumentId() {
        // Released projection: the prefix is a logical view of the same Book object family, so the
        // whole-work title stays reachable by the analyser and the journal names the whole document.
        Book book = story();
        assertEquals("Secret Title", book.prefix(1).title());
        Journal j = FirstReading.journalAt(book, 1);
        assertEquals("probe", j.content().get("documentId"));
        assertFalse(Json.write(j.toJson()).contains("Secret Title"), "the title itself is not emitted");
    }

    @Test
    void mentionIdsArePositionsAndShiftWhenEarlierTextInTheParagraphChanges() {
        Book book = story();
        List<String> before = ids(Analyzer.analyze(book));
        Book edited = book.withParagraphText("ch1.p1", "Yes. Mara Vell met Tobin at the gate. \"Come,\" said Mara.");
        List<String> after = ids(Analyzer.analyze(edited));
        assertEquals(List.of("m:ch1.p1:0-9", "m:ch1.p1:14-19", "m:ch1.p1:46-50", "m:ch2.p1:0-5", "m:ch2.p1:12-16"), before);
        assertEquals(List.of("m:ch1.p1:5-14", "m:ch1.p1:19-24", "m:ch1.p1:51-55", "m:ch2.p1:0-5", "m:ch2.p1:12-16"), after);
    }

    private static List<String> ids(Analysis a) {
        return a.cast().mentions().stream().map(Mention::id).collect(Collectors.toList());
    }

    @Test
    void quoteLocatorDistinguishesResolvedAmbiguousFoldedMissingAndRejected() {
        Book book = PlainTextBook.parse("He said \u201cgo.\u201d She said \u201cgo.\u201d\n\nOnce only.", "q", "t");
        assertInstanceOf(QuoteLocator.Resolved.class, QuoteLocator.resolve(book, QuoteLocator.Request.of("Once only")));
        assertInstanceOf(QuoteLocator.Ambiguous.class, QuoteLocator.resolve(book, QuoteLocator.Request.of("\u201cgo.\u201d")));
        QuoteLocator.Resolution folded = QuoteLocator.resolve(book, QuoteLocator.Request.of("He said \"go.\""));
        assertTrue(folded instanceof QuoteLocator.Resolved r && r.folded(), folded.toString());
        assertInstanceOf(QuoteLocator.NotFound.class, QuoteLocator.resolve(book, QuoteLocator.Request.of("absent words")));
        assertInstanceOf(QuoteLocator.Rejected.class, QuoteLocator.resolve(book, QuoteLocator.Request.of("  ")));
    }

    @Test
    void releasedBoundaryRuleRejectsCombiningMarksButAcceptsFlagAndZwjSplits() {
        Book cafe = PlainTextBook.parse("The cafe\u0301 shut.", "c", "t");
        assertInstanceOf(QuoteLocator.NotFound.class, QuoteLocator.resolve(cafe, QuoteLocator.Request.of("The cafe")));
        // Gaps closed by the 0.2.0 grapheme-aware binder (K3): these quotes end inside one user-perceived character.
        Book flag = PlainTextBook.parse("Flag \uD83C\uDDEF\uD83C\uDDF5 here", "f", "t");
        assertInstanceOf(QuoteLocator.Resolved.class, QuoteLocator.resolve(flag, QuoteLocator.Request.of("Flag \uD83C\uDDEF")));
        Book zwj = PlainTextBook.parse("Fam \uD83D\uDC69\u200D\uD83D\uDC67 end", "z", "t");
        assertInstanceOf(QuoteLocator.Resolved.class, QuoteLocator.resolve(zwj, QuoteLocator.Request.of("Fam \uD83D\uDC69\u200D")));
    }

    @Test
    void citationsCarryThreeOffsetUnitsForTheSpecificationFixture() {
        Book book = PlainTextBook.parse("A \uD83C\uDF0A A", "u", "t");
        Citation c = Citations.of(book, "ch1.p1", 5, 6);
        assertEquals(List.of(5, 6, 4, 5, 7, 8),
                List.of(c.start(), c.end(), c.startCodePoint(), c.endCodePoint(), c.startUtf8(), c.endUtf8()));
        assertInstanceOf(QuoteLocator.Ambiguous.class, QuoteLocator.resolve(book, QuoteLocator.Request.of("A")));
    }

    @Test
    void theReleasedJsonWriterIsDeterministicButNotCanonical() {
        // Insertion order, not a specified key order.
        assertEquals("{\"b\":1,\"a\":2}", Json.write(new java.util.LinkedHashMap<>(Map.of("b", 1L)) {
            {
                put("a", 2L);
            }
        }));
        // A lone surrogate is written unchanged; encoding it as UTF-8 would silently substitute '?'.
        assertEquals("\"\uD800\"", Json.write("\uD800"));
        // Binary floating point is written in full.
        assertEquals("0.30000000000000004", Json.write(0.1 + 0.2));
        assertThrows(Json.JsonException.class, () -> Json.parse("{\"a\":1,\"a\":2}"));
    }

    @Test
    void aDecisionLogWithATornLastLineCannotBeRead(@TempDir Path dir) throws IOException {
        Path log = dir.resolve("decisions.jsonl");
        Decision d = new Decision("d1", 1, "q1", Question.Kind.SPEAKER, Decision.Type.DEFER, "", Map.of(), "",
                List.of(), Map.of(), null);
        DecisionLog.append(log, d);
        assertEquals(1, DecisionLog.read(log).size());
        Files.writeString(log, "{\"schema\":\"literarynlp.decision.v1\",\"id\":\"d2", StandardCharsets.UTF_8,
                StandardOpenOption.APPEND);
        // Released recovery: none. The whole log becomes unreadable rather than reporting an incomplete tail.
        assertThrows(Json.JsonException.class, () -> DecisionLog.read(log));
    }

    @Test
    void appendRefusesAnOutOfSequenceDecisionButDoesNotLock(@TempDir Path dir) throws IOException {
        Path log = dir.resolve("decisions.jsonl");
        Decision first = new Decision("d1", 1, "q1", Question.Kind.SPEAKER, Decision.Type.DEFER, "", Map.of(), "",
                List.of(), Map.of(), null);
        DecisionLog.append(log, first);
        assertThrows(IllegalStateException.class, () -> DecisionLog.append(log, first));
    }

    @Test
    void renamingACharacterLeavesGenderOutputUnchanged() {
        // Released 0.1.0 gender came from cues in the text (pronouns, titles, gendered nouns, apposition),
        // never from a first-name list. Renaming must not change it. Since LIT-002A (F3) only the text's own
        // pronouns count; title and noun cues are gone (HonorificPolicyTest).
        String a = "Mara Vell crossed the yard. She stopped at the gate. Mr. Tobin waited.";
        String b = "Quillon Ash crossed the yard. She stopped at the gate. Mr. Tobin waited.";
        assertEquals(genders(PlainTextBook.parse(a, "a", "t")), genders(PlainTextBook.parse(b, "b", "t")));
    }

    private static List<String> genders(Book book) {
        return Analyzer.analyze(book).cast().entities().stream()
                .map(e -> e.gender() + ":" + e.genderEvidence().stream().map(ev -> ev.rule()).sorted().toList())
                .collect(Collectors.toList());
    }

}
