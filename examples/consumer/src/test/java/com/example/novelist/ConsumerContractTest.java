package com.example.novelist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import org.dynamisengine.literarynlp.analysis.Analysis;
import org.dynamisengine.literarynlp.analysis.Analyzer;
import org.dynamisengine.literarynlp.cast.CastEntity;
import org.dynamisengine.literarynlp.cast.IdentityProposal;
import org.dynamisengine.literarynlp.cast.Mention;
import org.dynamisengine.literarynlp.cast.MentionLink;
import org.dynamisengine.literarynlp.cast.QuoteAttribution;
import org.dynamisengine.literarynlp.editorial.Finding;
import org.dynamisengine.literarynlp.editorial.Setting;
import org.dynamisengine.literarynlp.interview.Decision;
import org.dynamisengine.literarynlp.interview.DecisionLog;
import org.dynamisengine.literarynlp.interview.Interview;
import org.dynamisengine.literarynlp.interview.Question;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.reading.FirstReading;
import org.dynamisengine.literarynlp.reading.Journal;
import org.dynamisengine.literarynlp.reading.Reinterpretation;
import org.dynamisengine.literarynlp.source.Book;
import org.dynamisengine.literarynlp.source.BookJson;
import org.dynamisengine.literarynlp.source.Citation;
import org.dynamisengine.literarynlp.source.Citations;
import org.dynamisengine.literarynlp.source.PlainTextBook;
import org.junit.jupiter.api.Test;

/**
 * One pass through every area of docs/API.md, using only the published jar: ingestion, offsets,
 * identities and occurrences, speakers, events and relationships, temporal findings, questions,
 * preview, correction, replay, staleness, revocation, and the two journals.
 */
class ConsumerContractTest {

    private static Book devStory() throws Exception {
        return BookJson.read(Path.of(System.getProperty("story")));
    }

    private static Setting devSetting() throws Exception {
        return Setting.read(Path.of(System.getProperty("setting")));
    }

    @Test
    void ingestionAndOffsets() throws Exception {
        Book plain = PlainTextBook.parse("""
                # The Quay

                “Is the ferry gone?” asked Ada Brook. ✦ Tom Brook shrugged.
                """, "quay", "The Quay");
        assertEquals("ch1.p1", plain.chapters().getFirst().paragraphs().getFirst().id());
        assertEquals(plain.revision(), BookJson.parse(BookJson.write(plain)).revision(), "JSON round trip");

        Analysis a = Analyzer.analyze(plain);
        String text = plain.paragraph("ch1.p1").orElseThrow().text();
        byte[] utf8 = text.getBytes(StandardCharsets.UTF_8);
        for (CastEntity e : a.cast().entities()) {
            Citation c = e.firstMention();
            assertEquals(c.text(), text.substring(c.start(), c.end()));
            assertEquals(c.text(), new String(Arrays.copyOfRange(utf8, c.startUtf8(), c.endUtf8()), StandardCharsets.UTF_8));
            assertEquals(text.codePointCount(0, c.start()), c.startCodePoint());
            assertTrue(c.paragraphDigest().startsWith("sha256:"));
            assertTrue(Citations.verify(plain, c).isValid());
        }
    }

    @Test
    void readingTheWholeStory() throws Exception {
        Book book = devStory();
        Analysis a = Analyzer.analyze(book);

        // candidate identities and their occurrences
        assertFalse(a.cast().entities().isEmpty());
        for (CastEntity e : a.cast().entities()) {
            assertTrue(e.id().startsWith("e:"));
            for (String mid : e.mentionIds()) {
                Mention m = a.cast().mention(mid).orElseThrow();
                assertEquals(e.id(), a.cast().links().get(m.id()).entityId());
            }
        }
        assertTrue(a.cast().links().values().stream().anyMatch(l -> l.status() == MentionLink.Status.AMBIGUOUS),
                "an unsettled name stays ambiguous");
        for (IdentityProposal p : a.cast().proposals()) {
            assertEquals("PROPOSED", p.status(), "identity is only ever proposed");
        }

        // quotation and speaker attribution
        assertTrue(a.cast().quotes().stream().anyMatch(q -> q.speakerStatus() == MentionLink.Status.LINKED));
        QuoteAttribution open = a.cast().quotes().stream()
                .filter(q -> q.speakerStatus() != MentionLink.Status.LINKED).findFirst().orElseThrow();
        assertFalse(open.candidates().isEmpty(), "an unattributed line lists its candidates");

        // events, relationships, temporal findings
        assertFalse(a.events().isEmpty());
        assertFalse(a.relationships().isEmpty());
        assertFalse(a.times().isEmpty());
        Interview.State s = Interview.state(a, FirstReading.read(book), devSetting(), DecisionLog.empty());
        List<Finding> findings = s.view().findings();
        assertTrue(findings.stream().anyMatch(f -> f.kind() == Finding.Kind.TRAVEL));
        findings.forEach(f -> f.evidence().forEach(e -> assertTrue(Citations.verify(book, e.citation()).isValid())));

        // the JSON forms carry their schema names
        assertEquals("literarynlp.analysis.v1", Json.asObject(Json.parse(Json.write(a))).get("schema"));
    }

    @Test
    void questionsPreviewCorrectionReplayAndJournals(@org.junit.jupiter.api.io.TempDir Path tmp) throws Exception {
        Book book = devStory();
        Setting setting = devSetting();
        Analysis a = Analyzer.analyze(book);
        List<Journal> journals = FirstReading.read(book);
        Interview.State s = Interview.state(a, journals, setting, DecisionLog.empty());

        List<Question> open = Interview.questions(s, 0);
        for (int i = 1; i < open.size(); i++) {
            assertTrue(open.get(i - 1).score() >= open.get(i).score(), "questions are ranked");
        }
        Question q = Interview.withEffects(s, open.getFirst());
        assertNotNull(q.explanations().get(1).effect(), "a preview of each answer");

        Decision d = Interview.decide(s, q, Decision.Type.CORRECT, q.explanations().get(1).id(), null, "author's answer");
        Path log = tmp.resolve("decisions.jsonl");
        DecisionLog.append(log, d);
        DecisionLog reread = DecisionLog.read(log);
        assertEquals(1, reread.size());
        Interview.State after = Interview.state(a, journals, setting, reread);
        assertEquals(DecisionLog.Status.ACTIVE, after.replay().status().get(d.id()));
        assertTrue(after.view().reinterpretations().stream().map(Reinterpretation::cause).anyMatch("AUTHOR"::equals));

        // the first reading is untouched by the author's answer
        List<String> before = journals.stream().map(Journal::digest).toList();
        assertEquals(before, FirstReading.read(book).stream().map(Journal::digest).toList());

        // an edit to a cited paragraph makes the decision stale; a revocation withdraws it
        String pid = d.citations().getFirst().paragraphId();
        Book edited = book.withParagraphText(pid, book.paragraph(pid).orElseThrow().text() + " The rain stopped.");
        assertEquals(DecisionLog.Status.STALE, reread.replay(Analyzer.analyze(edited), setting).status().get(d.id()));
        Decision undo = Interview.revoke(after, d.id(), "changed my mind");
        assertEquals(DecisionLog.Status.REVOKED,
                Interview.state(a, journals, setting, reread.with(undo)).replay().status().get(d.id()));
        assertTrue(Files.size(log) > 0);
    }
}
