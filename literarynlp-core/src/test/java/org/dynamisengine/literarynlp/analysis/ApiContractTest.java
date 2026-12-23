package org.dynamisengine.literarynlp.analysis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.dynamisengine.literarynlp.editorial.Setting;
import org.dynamisengine.literarynlp.interview.Decision;
import org.dynamisengine.literarynlp.interview.DecisionLog;
import org.dynamisengine.literarynlp.interview.Interview;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.reading.FirstReading;
import org.dynamisengine.literarynlp.reading.Journal;
import org.dynamisengine.literarynlp.reading.Retrospective;
import org.dynamisengine.literarynlp.source.Book;
import org.dynamisengine.literarynlp.source.BookJson;
import org.dynamisengine.literarynlp.source.Citation;
import org.dynamisengine.literarynlp.source.Citations;
import org.dynamisengine.literarynlp.source.NormalizedText;
import org.dynamisengine.literarynlp.source.PlainTextBook;
import org.junit.jupiter.api.Test;

/**
 * The guarantees docs/API.md makes to consumers: deterministic output, safe concurrent use of the
 * static entry points, immutable results, stable schema names, offsets in three units that agree,
 * and errors raised as documented.
 */
class ApiContractTest {

    private static final String STORY = """
            # One

            Ada Brook reached Kell on 3 May 1871. “Is the ferry gone?” she asked.

            “Gone at noon,” said Tom Brook. Her brother shrugged. 𝔄 lantern hung over the door.

            # Two

            “Then we wait,” Ada said. Somebody laughed. “Wait for what?”
            """;

    private static Book book() {
        return PlainTextBook.parse(STORY, "contract", "Contract");
    }

    @Test
    void analysingTheSameBookTwiceGivesByteIdenticalJson() {
        String first = Json.write(Analyzer.analyze(book()));
        String second = Json.write(Analyzer.analyze(book()));
        assertEquals(first, second);
        List<String> j1 = FirstReading.read(book()).stream().map(Journal::digest).toList();
        List<String> j2 = FirstReading.read(book()).stream().map(Journal::digest).toList();
        assertEquals(j1, j2);
    }

    @Test
    void concurrentCallersSeeTheSameResults() throws Exception {
        Book b = book();
        String expected = Json.write(Analyzer.analyze(b)) + Json.write(FirstReading.read(b).getLast());
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            List<Future<String>> results = new ArrayList<>();
            for (int i = 0; i < 32; i++) {
                results.add(pool.submit(() -> Json.write(Analyzer.analyze(b)) + Json.write(FirstReading.read(b).getLast())));
            }
            for (Future<String> f : results) {
                assertEquals(expected, f.get());
            }
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void resultsAndSharedConstantsAreImmutable() {
        Analysis a = Analyzer.analyze(book());
        assertThrows(UnsupportedOperationException.class, () -> a.cast().mentions().clear());
        assertThrows(UnsupportedOperationException.class, () -> a.cast().entities().clear());
        assertThrows(UnsupportedOperationException.class, () -> a.events().clear());
        assertThrows(UnsupportedOperationException.class, () -> a.book().chapters().clear());
        assertThrows(UnsupportedOperationException.class, () -> Analyzer.STAGES.set(0, "x"));
        assertThrows(UnsupportedOperationException.class, () -> NormalizedText.QUOTATION.clear());
        Journal journal = FirstReading.read(a.book()).getLast();
        assertThrows(UnsupportedOperationException.class, () -> journal.content().put("cast", List.of()));
        assertThrows(UnsupportedOperationException.class,
                () -> ((List<?>) journal.content().get("cast")).clear(), "nested journal content is read-only too");
        assertThrows(UnsupportedOperationException.class, () -> a.statistics().clear());
        Book dev = org.dynamisengine.literarynlp.Fixtures.devBook();
        Analysis da = Analyzer.analyze(dev);
        Interview.State s = Interview.state(da, FirstReading.read(dev), org.dynamisengine.literarynlp.Fixtures.devSetting(),
                DecisionLog.empty());
        DecisionLog before = s.log();
        Decision d = Interview.decide(s, Interview.questions(s, 0).getFirst(), Decision.Type.DEFER, null, null, "later");
        DecisionLog after = before.with(d);
        assertEquals(0, before.size(), "with() returns a new log and leaves the old one unchanged");
        assertEquals(1, after.size());
    }

    @Test
    void schemaNamesAreStable() {
        Analysis a = Analyzer.analyze(book());
        List<Journal> journals = FirstReading.read(a.book());
        assertEquals("literarynlp.book.v1", Book.SCHEMA);
        assertEquals("literarynlp.analysis.v1", Json.asObject(a.toJson()).get("schema"));
        assertEquals("literarynlp.journal.v1", Json.asObject(journals.getFirst().toJson()).get("schema"));
        assertEquals("literarynlp.retrospective.v1",
                Json.asObject(Retrospective.of(a, journals, org.dynamisengine.literarynlp.reading.AuthorKnowledge.none())
                        .toJson()).get("schema"));
        assertEquals("literarynlp.decision.v1", Decision.SCHEMA);
        assertEquals("literarynlp.setting.v1", Setting.SCHEMA);
    }

    @Test
    void everyCitationCarriesAgreeingOffsetsInThreeUnits() {
        Book b = book();
        Analysis a = Analyzer.analyze(b);
        int checked = 0;
        for (var m : a.cast().entities()) {
            Citation c = m.firstMention();
            String paragraph = b.paragraph(c.paragraphId()).orElseThrow().text();
            assertEquals(c.text(), paragraph.substring(c.start(), c.end()));
            int cpStart = paragraph.codePointCount(0, c.start());
            assertEquals(cpStart, c.startCodePoint());
            assertEquals(cpStart + c.text().codePointCount(0, c.text().length()), c.endCodePoint());
            byte[] utf8 = paragraph.getBytes(StandardCharsets.UTF_8);
            assertEquals(c.text(), new String(Arrays.copyOfRange(utf8, c.startUtf8(), c.endUtf8()), StandardCharsets.UTF_8));
            assertTrue(Citations.verify(b, c).isValid());
            checked++;
        }
        assertTrue(checked >= 2, "the story names Ada Brook and Tom Brook");
        // A citation after a supplementary character: UTF-16 and code-point offsets differ by one.
        Citation after = Citations.of(b, "ch1.p2", b.paragraph("ch1.p2").orElseThrow().text().indexOf("lantern"),
                b.paragraph("ch1.p2").orElseThrow().text().indexOf("lantern") + 7);
        String p2 = b.paragraph("ch1.p2").orElseThrow().text();
        assertEquals(after.start() - 1, after.startCodePoint(), "𝔄 is two UTF-16 units but one code point");
        assertEquals(p2.substring(0, after.start()).getBytes(StandardCharsets.UTF_8).length, after.startUtf8(),
                "UTF-8 offsets count bytes: 4 for 𝔄, 3 for each curly quotation mark");
        Book edited = b.withParagraphText("ch1.p2", b.paragraph("ch1.p2").orElseThrow().text() + " Rain fell.");
        assertFalse(Citations.verify(edited, after).isValid(), "a changed paragraph invalidates its citations");
    }

    @Test
    void errorsAreRaisedAsDocumented() {
        assertThrows(org.dynamisengine.literarynlp.json.Json.JsonException.class,
                () -> BookJson.parse("{\"schema\": \"literarynlp.book.v9\", \"documentId\": \"x\", \"chapters\": []}"));
        assertThrows(org.dynamisengine.literarynlp.json.Json.JsonException.class, () -> BookJson.parse("not json"));
        assertThrows(IllegalArgumentException.class, () -> book().withParagraphText("ch9.p9", "x"));
        assertThrows(IllegalArgumentException.class, () -> Decision.fromJson(Map.of("schema", "something else")));
        Book b = book();
        String json = BookJson.write(b);
        assertEquals(b.revision(), BookJson.parse(json).revision(), "the JSON form round-trips");
    }
}
