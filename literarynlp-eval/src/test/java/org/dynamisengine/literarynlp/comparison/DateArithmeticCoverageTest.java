package org.dynamisengine.literarynlp.comparison;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.dynamisengine.literarynlp.analysis.Analysis;
import org.dynamisengine.literarynlp.analysis.Analyzer;
import org.dynamisengine.literarynlp.editorial.Finding;
import org.dynamisengine.literarynlp.editorial.Timeline;
import org.dynamisengine.literarynlp.events.TimeExpression;
import org.dynamisengine.literarynlp.interview.Decision;
import org.dynamisengine.literarynlp.interview.DecisionLog;
import org.dynamisengine.literarynlp.interview.Interview;
import org.dynamisengine.literarynlp.interview.Question;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.reading.AuthorKnowledge;
import org.dynamisengine.literarynlp.reading.FirstReading;
import org.dynamisengine.literarynlp.reading.Journal;
import org.dynamisengine.literarynlp.reading.Retrospective;
import org.dynamisengine.literarynlp.source.Book;
import org.junit.jupiter.api.Test;

/**
 * Task 6: HeidelTime (temporal tagging, GPL, needs TreeTagger) and Choco (constraint solving) versus the
 * core's simple date arithmetic. Neither is downloaded. This test shows the core arithmetic already covers
 * every qualification case of the dev story: explicit dates, year inference with its evidence, exact
 * relative durations, a vague span kept as an interval that ends in {@code UNCERTAIN} (once the author has
 * answered the Marra/Mara spelling question, as the interview would ask), and an era date kept as
 * written. It also asserts that neither tool is on the class path.
 */
class DateArithmeticCoverageTest {

    private static TimeExpression time(Analysis a, String text) {
        for (TimeExpression t : a.times()) {
            if (t.citation().text().equals(text)) {
                return t;
            }
        }
        throw new AssertionError("no time expression '" + text + "'");
    }

    private static Finding travel(List<Finding> findings, String from, String to, String paragraphId) {
        for (Finding f : findings) {
            if (f.kind() == Finding.Kind.TRAVEL && from.equals(f.details().get("from")) && to.equals(f.details().get("to"))
                    && f.evidence().stream().anyMatch(e -> e.citation().paragraphId().equals(paragraphId))) {
                return f;
            }
        }
        throw new AssertionError("no travel finding " + from + " -> " + to + " citing " + paragraphId);
    }

    @Test
    void coreArithmeticCoversTheQualificationCases() {
        Book book = EvalSupport.book("dev");
        Analysis a = Analyzer.analyze(book);
        Timeline timeline = Timeline.of(a.times(), a.segmented());
        List<Finding> findings = Retrospective.of(a, FirstReading.read(book),
                AuthorKnowledge.of(EvalSupport.setting("dev"))).findings();
        Map<String, Object> report = Json.obj();
        List<String> covered = new ArrayList<>();

        // Explicit date.
        TimeExpression explicit = time(a, "3 March 1871");
        assertEquals(TimeExpression.Kind.ABSOLUTE, explicit.kind());
        assertEquals(LocalDate.of(1871, 3, 3), timeline.resolve(explicit).date());
        assertFalse(timeline.resolve(explicit).yearInferred());
        covered.add("explicit date: '3 March 1871' -> 1871-03-03");

        // Year inference, with the passage the year came from as evidence.
        TimeExpression noYear = time(a, "6 March");
        Timeline.Resolved r = timeline.resolve(noYear);
        assertEquals(LocalDate.of(1871, 3, 6), r.date());
        assertTrue(r.yearInferred());
        assertEquals("5 March 1871", r.yearSource().citation().text());
        Finding inferred = findings.stream().filter(f -> f.kind() == Finding.Kind.YEAR_INFERRED
                && "6 March".equals(f.details().get("written"))).findFirst().orElseThrow();
        assertEquals(Finding.Severity.INFO, inferred.severity());
        assertTrue(inferred.evidence().stream().anyMatch(e -> e.rule().equals("YEAR_SOURCE")));
        covered.add("year inference: '6 March' -> 1871-03-06 from '5 March 1871', cited as YEAR_SOURCE");

        // A birth year does not set the narrative year; a date in a document ("dated 2 March") does not move the story.
        TimeExpression birth = time(a, "1801");
        assertEquals(TimeExpression.Kind.YEAR, birth.kind());
        assertEquals(Integer.valueOf(1871), timeline.narrativeYearAt(time(a, "July")));
        covered.add("birth year 1801 does not reset the narrative year (still 1871 at 'July')");

        // Exact intervals between dates: the 1-day journey that the setting says needs 3 days, and a 4-day control.
        Finding fast = travel(findings, "Harrowgate", "Ostwick", "ch3.p1");
        assertEquals(Finding.Severity.WARNING, fast.severity());
        assertEquals(1L, ((Number) fast.details().get("minDays")).longValue());
        assertEquals(1L, ((Number) fast.details().get("maxDays")).longValue());
        Finding control = travel(findings, "Ostwick", "Harrowgate", "ch3.p6");
        assertEquals(Finding.Severity.CONSISTENT, control.severity());
        assertEquals(4L, ((Number) control.details().get("minDays")).longValue());
        covered.add("exact interval: Harrowgate->Ostwick 1 day vs 3 required -> WARNING; Ostwick->Harrowgate 4 days -> CONSISTENT");

        // Relative durations: "last year" is an exact span; "Some days later" is vague and stays an interval.
        TimeExpression lastYear = time(a, "last year");
        assertEquals(TimeExpression.Kind.RELATIVE, lastYear.kind());
        assertTrue(lastYear.exact());
        assertEquals(-1, lastYear.direction());
        TimeExpression vague = time(a, "Some days later");
        assertEquals(TimeExpression.Kind.RELATIVE, vague.kind());
        assertFalse(vague.exact());
        assertTrue(vague.minDays() < vague.maxDays());
        // Mara's return is only her journey once 'Marra' is known to be her: the author answers the spelling
        // question as a typo (the interview path StoryEvaluator also simulates). Before that answer there is
        // no Ostwick stop for Mara, so the journey is not checked at all rather than guessed.
        assertTrue(findings.stream().noneMatch(f -> f.kind() == Finding.Kind.TRAVEL
                && f.evidence().stream().anyMatch(e -> e.citation().paragraphId().equals("ch3.p5"))));
        Finding uncertain = travel(afterTypoAnswer(a, book), "Ostwick", "Harrowgate", "ch3.p5");
        assertEquals(Finding.Severity.UNCERTAIN, uncertain.severity());
        long lo = ((Number) uncertain.details().get("minDays")).longValue();
        long hi = ((Number) uncertain.details().get("maxDays")).longValue();
        long need = ((Number) uncertain.details().get("requiredDays")).longValue();
        assertTrue(lo < need && need <= hi, "the interval straddles the required days");
        covered.add("vague span: 'Some days later' = " + vague.minDays() + "-" + vague.maxDays() + " days -> journey "
                + lo + "-" + hi + " days vs " + need + " required -> UNCERTAIN (after the author's Marra=Mara typo answer;"
                + " before it the journey is not checked)");

        // Era date: kept as written, never converted.
        TimeExpression era = time(a, "Meiji 4");
        assertEquals(TimeExpression.Kind.ERA, era.kind());
        assertNull(era.year());
        assertNull(timeline.resolve(era));
        Finding eraFinding = findings.stream().filter(f -> f.kind() == Finding.Kind.ERA_DATE).findFirst().orElseThrow();
        assertEquals("Meiji 4", eraFinding.details().get("written"));
        assertFalse(eraFinding.details().containsKey("resolved"));
        covered.add("era date: 'Meiji 4' kept as written, no Gregorian conversion");

        // Age arithmetic against the narrative year.
        Finding age = findings.stream().filter(f -> f.kind() == Finding.Kind.AGE).findFirst().orElseThrow();
        assertEquals(Finding.Severity.CONSISTENT, age.severity());
        covered.add("age: born 1801, seventy in 1871 -> CONSISTENT");

        report.put("covered", covered);
        report.put("timeExpressions", a.times().size());
        report.put("findingsByKind", countByKind(findings));
        report.put("heidelTime", "not used: GPL-3.0 (unverified locally), needs TreeTagger for part-of-speech tags");
        report.put("choco", "not used: BSD-4-Clause (unverified locally); no constraint problem here needs a solver");
        EvalSupport.writeReport("date-arithmetic", report);
        System.out.println("[dates] " + covered);
    }

    /** Findings after the author answers the Marra/Mara spelling question as a typo. */
    private static List<Finding> afterTypoAnswer(Analysis a, Book book) {
        List<Journal> journals = FirstReading.read(book);
        Interview.State s = Interview.state(a, journals, EvalSupport.setting("dev"), DecisionLog.empty());
        for (Question q : Interview.questions(s, 0)) {
            if (q.kind() != Question.Kind.SPELLING) {
                continue;
            }
            Map<String, String> p = q.explanations().getFirst().payload();
            if (Set.of("Marra", "Mara").equals(Set.of(p.get("suspect"), p.get("other")))) {
                Decision d = Interview.decide(s, q, Decision.Type.CONFIRM, "typo", null, "simulated author answer");
                return Interview.state(a, journals, s.setting(), s.log().with(d)).view().findings();
            }
        }
        throw new AssertionError("no Marra/Mara spelling question");
    }

    @Test
    void neitherHeidelTimeNorChocoIsOnTheClassPath() {
        assertThrows(ClassNotFoundException.class, () -> Class.forName("de.unihd.dbs.heideltime.standalone.HeidelTimeStandalone"));
        assertThrows(ClassNotFoundException.class, () -> Class.forName("org.chocosolver.solver.Model"));
    }

    private static Map<String, Object> countByKind(List<Finding> findings) {
        Map<String, Object> m = Json.obj();
        for (Finding f : findings) {
            String k = f.kind() + "/" + f.severity();
            m.put(k, ((Integer) m.getOrDefault(k, 0)) + 1);
        }
        return m;
    }
}
