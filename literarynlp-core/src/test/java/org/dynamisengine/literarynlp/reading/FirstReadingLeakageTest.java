package org.dynamisengine.literarynlp.reading;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.dynamisengine.literarynlp.Fixtures;
import org.dynamisengine.literarynlp.analysis.Analysis;
import org.dynamisengine.literarynlp.analysis.Analyzer;
import org.dynamisengine.literarynlp.cast.CastEntity;
import org.dynamisengine.literarynlp.interview.Decision;
import org.dynamisengine.literarynlp.interview.DecisionLog;
import org.dynamisengine.literarynlp.interview.Interview;
import org.dynamisengine.literarynlp.interview.Question;
import org.dynamisengine.literarynlp.source.Book;
import org.dynamisengine.literarynlp.source.Chapter;
import org.dynamisengine.literarynlp.source.Paragraph;
import org.junit.jupiter.api.Test;

/**
 * Zero future leakage: an appended revelation, a whole-text analysis run first, and author decisions
 * cannot change an earlier journal: not its frequencies, indexes, ids or answers.
 */
class FirstReadingLeakageTest {

    private static final Chapter REVELATION = new Chapter("ch5", "Afterword", List.of(
            new Paragraph("ch5.p1", "The stranger on the landing was Edith Hale, and Mara Quill had known it all along."),
            new Paragraph("ch5.p2", "Mara Quill wrote to Mara Quill's sister about Old Crow, and Mara Quill signed it Mara.")));

    private static List<String> digests(List<Journal> journals) {
        List<String> out = new ArrayList<>();
        for (Journal j : journals) {
            out.add(j.digest());
        }
        return out;
    }

    @Test
    void appendedRevelationCannotChangeEarlierJournals() {
        Book book = Fixtures.devBook();
        List<Journal> before = FirstReading.read(book);
        Book extended = book.withAppendedChapter(REVELATION);
        // Warm every code path on the extended text first: if any state survived between calls, it would show.
        Analyzer.analyze(extended);
        List<Journal> after = FirstReading.read(extended);
        assertEquals(before.size() + 1, after.size());
        assertEquals(digests(before), digests(after.subList(0, before.size())));
        for (int i = 0; i < before.size(); i++) {
            assertEquals(before.get(i).content(), after.get(i).content(), "journal " + (i + 1));
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void frequenciesComeFromThePrefixOnly() {
        Book book = Fixtures.devBook();
        Book extended = book.withAppendedChapter(REVELATION);
        List<Journal> journals = FirstReading.read(extended);
        Map<String, Integer> last = (Map<String, Integer>) ((Map<String, Object>) journals.getLast().content()
                .get("statistics")).get("nameFrequencies");
        Map<String, Integer> previous = (Map<String, Integer>) ((Map<String, Object>) journals.get(journals.size() - 2)
                .content().get("statistics")).get("nameFrequencies");
        assertTrue(last.getOrDefault("Mara Quill", 0) > previous.getOrDefault("Mara Quill", 0),
                "the appended chapter adds Mara Quill mentions to the last journal only");
        Analysis prefix = Analyzer.analyze(book.prefix(4));
        assertEquals(((Map<String, Object>) prefix.statistics()).get("nameFrequencies"), previous);
    }

    @Test
    void entityIdsAreStableAcrossPrefixes() {
        Book book = Fixtures.devBook();
        Analysis whole = Analyzer.analyze(book);
        for (int k = 1; k <= book.chapters().size(); k++) {
            Analysis prefix = Analyzer.analyze(book.prefix(k));
            for (CastEntity e : prefix.cast().entities()) {
                if (e.origin() == CastEntity.Origin.NAMED) {
                    assertTrue(whole.cast().entity(e.id()).isPresent(), "entity " + e.id() + " from prefix " + k);
                }
            }
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void revelationIsAbsentBeforeItsChapterAndPresentAfter() {
        Book book = Fixtures.devBook();
        List<Journal> journals = FirstReading.read(book);
        String ferryman = "e:ch1.p2:86-98";
        for (Journal j : journals) {
            boolean asked = false;
            for (Map<String, Object> q : (List<Map<String, Object>>) j.content().get("identityQuestions")) {
                asked |= Set.of(q.get("a"), q.get("b")).contains(ferryman) && "TEXT_ASSERTED".equals(q.get("basis"));
            }
            assertEquals(j.chapters() >= 4, asked, "journal after chapter " + j.chapters());
        }
    }

    @Test
    void authorDecisionsNeverReachTheFirstReading() {
        Book book = Fixtures.devBook();
        List<Journal> journals = FirstReading.read(book);
        Analysis a = Analyzer.analyze(book);
        Interview.State s = Interview.state(a, journals, Fixtures.devSetting(), DecisionLog.empty());
        Retrospective beforeView = s.view();
        Question mrHale = Interview.find(Interview.questions(s, 0), "Q:mention:m:ch3.p3:1-9");
        Decision d = Interview.decide(s, mrHale, Decision.Type.CORRECT, "x2", null, "Arthur is meant");
        Interview.State after = Interview.state(a, journals, Fixtures.devSetting(), s.log().with(d));
        assertNotEquals(beforeView.mentions().get("m:ch3.p3:1-9"), after.view().mentions().get("m:ch3.p3:1-9"));
        assertEquals(digests(journals), digests(FirstReading.read(book)), "journals recomputed after a decision");
        assertEquals(digests(journals), digests(after.journals()), "the journals given to the interview are untouched");
        boolean stillAmbiguous = journals.get(2).content().toString().contains("m:ch3.p3:1-9")
                && journals.get(2).content().toString().contains("AMBIGUOUS");
        assertTrue(stillAmbiguous, "chapter 3 journal still records 'Mr. Hale' as ambiguous");
    }

    @Test
    void retrospectiveShowsTheRevelationSeparately() {
        Book book = Fixtures.devBook();
        List<Journal> journals = FirstReading.read(book);
        Retrospective r = Retrospective.of(book, journals, AuthorKnowledge.none());
        Reinterpretation ferryman = r.reinterpretations().stream()
                .filter(x -> x.id().contains("e:ch1.p2:86-98")).findFirst().orElseThrow();
        assertEquals("TEXT", ferryman.cause());
        assertEquals(List.of(1, 2, 3, 4), ferryman.chapters());
        assertTrue(ferryman.evidence().stream().anyMatch(e -> e.citation().paragraphId().equals("ch4.p2")));
        assertTrue(r.reinterpretations().stream().anyMatch(x -> x.kind() == Reinterpretation.Kind.SPEAKER_IDENTIFIED
                && x.subject().equals("q:ch1.p4:1-30")), "the ferryman's first line is now Tomas Hale's");
        assertFalse(journals.getFirst().content().toString().contains("Tomas Hale (the ferryman"),
                "journals do not carry reinterpretations");
    }
}
