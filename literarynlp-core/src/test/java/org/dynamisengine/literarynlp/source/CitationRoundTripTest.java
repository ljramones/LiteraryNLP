package org.dynamisengine.literarynlp.source;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.dynamisengine.literarynlp.Fixtures;
import org.dynamisengine.literarynlp.analysis.Analysis;
import org.dynamisengine.literarynlp.analysis.Analyzer;
import org.dynamisengine.literarynlp.cast.Mention;
import org.dynamisengine.literarynlp.cast.QuoteAttribution;
import org.dynamisengine.literarynlp.editorial.Finding;
import org.dynamisengine.literarynlp.events.Event;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.reading.AuthorKnowledge;
import org.dynamisengine.literarynlp.reading.FirstReading;
import org.dynamisengine.literarynlp.reading.Retrospective;
import org.junit.jupiter.api.Test;

/** Every citation the library emits leads back to the exact passage, in all three offset units. */
class CitationRoundTripTest {

    @Test
    void everyEmittedCitationRoundTripsExactly() {
        Book book = Fixtures.devBook();
        Analysis a = Analyzer.analyze(book);
        List<Citation> all = new ArrayList<>();
        for (Mention m : a.cast().mentions()) {
            all.add(Citations.of(book, m.paragraphId(), m.start(), m.end()));
        }
        for (QuoteAttribution q : a.cast().quotes()) {
            all.add(q.content());
            q.evidence().forEach(e -> all.add(e.citation()));
        }
        for (Event e : a.events()) {
            all.add(e.trigger());
            all.add(e.sentence());
        }
        Retrospective r = Retrospective.of(a, FirstReading.read(book), AuthorKnowledge.of(Fixtures.devSetting()));
        for (Finding f : r.findings()) {
            f.evidence().forEach(e -> all.add(e.citation()));
        }
        assertTrue(all.size() > 300, "expected a substantial number of citations, got " + all.size());
        for (Citation c : all) {
            assertEquals(CitationCheck.Status.VALID, Citations.verify(book, c).status(), c.locator());
            Citation viaJson = Citation.fromJson(Json.parseObject(Json.write(c.toJson())));
            assertEquals(c, viaJson);
            Citation viaCodePoints = Citations.ofCodePoints(book, c.paragraphId(), c.startCodePoint(), c.endCodePoint());
            Citation viaUtf8 = Citations.ofUtf8(book, c.paragraphId(), c.startUtf8(), c.endUtf8());
            assertEquals(c, viaCodePoints);
            assertEquals(c, viaUtf8);
            String paragraph = book.paragraph(c.paragraphId()).orElseThrow().text();
            assertEquals(paragraph.substring(c.start(), c.end()), c.text());
        }
    }

    @Test
    void offsetsDifferAfterAstralCharacterAndAccents() {
        Book book = new Book("astral", "t", List.of(new Chapter("c1", "", List.of(
                new Paragraph("p1", "The 🏮 lantern lit Zoë and Zoe\u0308.")))));
        Citation c = Citations.of(book, "p1", "The 🏮 lantern lit ".length(), "The 🏮 lantern lit Zoë".length());
        assertEquals("Zoë", c.text());
        assertEquals(c.start() - 1, c.startCodePoint(), "the lantern is two UTF-16 units, one code point");
        assertEquals(c.startCodePoint() + 3, c.startUtf8(), "the lantern is four UTF-8 bytes");
        assertEquals(CitationCheck.Status.VALID, Citations.verify(book, c).status());
    }

    @Test
    void staleMalformedAndForeignCitationsAreRejected() {
        Book book = Fixtures.devBook();
        Citation c = Citations.of(book, "ch3.p3", 1, 9);
        assertEquals("Mr. Hale", c.text());
        Book edited = book.withParagraphText("ch3.p3", "“Mr. Hale wants the survey done before the thaw,” Zoë said.");
        assertEquals(CitationCheck.Status.STALE, Citations.verify(edited, c).status());
        Book renamed = new Book("other-doc", book.title(), book.chapters());
        assertEquals(CitationCheck.Status.WRONG_DOCUMENT, Citations.verify(renamed, c).status());
        Citation wrongText = new Citation(c.documentId(), c.chapterId(), c.paragraphId(), c.paragraphDigest(), c.start(),
                c.end(), c.startCodePoint(), c.endCodePoint(), c.startUtf8(), c.endUtf8(), "Mr. Hall");
        assertEquals(CitationCheck.Status.TEXT_MISMATCH, Citations.verify(book, wrongText).status());
        Citation badUtf8 = new Citation(c.documentId(), c.chapterId(), c.paragraphId(), c.paragraphDigest(), c.start(),
                c.end(), c.startCodePoint(), c.endCodePoint(), c.startUtf8() + 1, c.endUtf8(), c.text());
        assertEquals(CitationCheck.Status.MALFORMED, Citations.verify(book, badUtf8).status());
        Citation unknown = new Citation(c.documentId(), "ch9", "ch9.p1", c.paragraphDigest(), 0, 1, 0, 1, 0, 1, "x");
        assertEquals(CitationCheck.Status.UNKNOWN_PARAGRAPH, Citations.verify(book, unknown).status());
    }

    @Test
    void repeatedWordingIsNeverGuessed() {
        Book book = Fixtures.devBook();
        QuoteLocator.Resolution r = QuoteLocator.resolve(book, QuoteLocator.Request.of("Mara"));
        assertInstanceOf(QuoteLocator.Ambiguous.class, r);
        QuoteLocator.Resolution scoped = QuoteLocator.resolve(book, QuoteLocator.Request.of("Mr. Hale").in("ch3.p3"));
        assertInstanceOf(QuoteLocator.Resolved.class, scoped);
        QuoteLocator.Resolution second = QuoteLocator.resolve(book, QuoteLocator.Request.of("Mara").occurrence(2));
        assertInstanceOf(QuoteLocator.Resolved.class, second);
    }

    @Test
    void foldedQuotationMapsBackToOriginalText() {
        Book book = Fixtures.devBook();
        QuoteLocator.Resolution r = QuoteLocator.resolve(book,
                QuoteLocator.Request.of("\"Mr. Hale wants the survey finished before the thaw,\"").in("ch3.p3"));
        QuoteLocator.Resolved ok = assertInstanceOf(QuoteLocator.Resolved.class, r);
        assertTrue(ok.folded());
        assertTrue(ok.citation().text().startsWith("“"), ok.citation().text());
        assertEquals(CitationCheck.Status.VALID, Citations.verify(book, ok.citation()).status());
    }
}
