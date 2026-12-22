package com.example.novelist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.dynamisengine.literarynlp.interview.Decision;
import org.dynamisengine.literarynlp.interview.DecisionLog;
import org.dynamisengine.literarynlp.interview.Question;
import org.dynamisengine.literarynlp.reading.FirstReading;
import org.dynamisengine.literarynlp.reading.Journal;
import org.dynamisengine.literarynlp.reading.Reinterpretation;
import org.dynamisengine.literarynlp.source.BookJson;
import org.dynamisengine.literarynlp.source.CitationCheck;
import org.dynamisengine.literarynlp.source.Citations;
import org.dynamisengine.literarynlp.source.Evidence;
import org.junit.jupiter.api.Test;

/** Exercises the published jar exactly as a separate application would. */
class ReadingSessionTest {

    @Test
    void questionPassagesCorrectionAndIntactJournals() throws Exception {
        Path story = Path.of(System.getProperty("story"));
        Path setting = Path.of(System.getProperty("setting"));
        ReadingSession s = new ReadingSession(story, setting, DecisionLog.empty());
        List<String> before = new ArrayList<>();
        for (Journal j : s.journals()) {
            before.add(j.digest());
        }

        Question q = s.topQuestion();
        assertEquals("Q:mention:m:ch3.p3:1-9", q.id());
        for (Evidence e : q.evidence()) {
            assertEquals(CitationCheck.Status.VALID, Citations.verify(s.state().analysis().book(), e.citation()).status());
        }
        assertTrue(q.evidence().stream().map(e -> e.citation().paragraphId()).distinct().count() >= 2,
                "both passages are shown");

        Decision d = s.answer(q, Decision.Type.CORRECT, "x2", "Mr. Hale is the father");
        assertEquals("d1", d.id());
        Reinterpretation r = s.state().view().reinterpretations().stream()
                .filter(x -> x.cause().equals("AUTHOR")).findFirst().orElseThrow();
        assertTrue(r.retrospective().contains("Arthur Hale"), r.retrospective());

        List<String> after = new ArrayList<>();
        for (Journal j : FirstReading.read(BookJson.read(story))) {
            after.add(j.digest());
        }
        assertEquals(before, after, "first-reading journals are unchanged");
    }
}
