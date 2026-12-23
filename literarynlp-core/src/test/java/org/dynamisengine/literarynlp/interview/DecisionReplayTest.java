package org.dynamisengine.literarynlp.interview;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.dynamisengine.literarynlp.Fixtures;
import org.dynamisengine.literarynlp.analysis.Analysis;
import org.dynamisengine.literarynlp.analysis.Analyzer;
import org.dynamisengine.literarynlp.cast.IdentityView;
import org.dynamisengine.literarynlp.cast.MentionLink;
import org.dynamisengine.literarynlp.editorial.Finding;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.reading.FirstReading;
import org.dynamisengine.literarynlp.reading.Journal;
import org.dynamisengine.literarynlp.reading.Reinterpretation;
import org.dynamisengine.literarynlp.source.Book;
import org.dynamisengine.literarynlp.source.CitationCheck;
import org.dynamisengine.literarynlp.source.Citations;
import org.dynamisengine.literarynlp.source.Evidence;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Ranked questions, answers, replay, revocation, corrections that survive, and stale evidence. */
class DecisionReplayTest {
    private static final String MR_HALE = "Q:mention:m:ch3.p3:1-9";
    private static final String NOT_TONIGHT = "Q:speaker:q:ch3.p8:64-76";
    private static final String SPELLING = "Q:spelling:Mara|Marra";

    private static Interview.State start(Book book) {
        Analysis a = Analyzer.analyze(book);
        List<Journal> journals = FirstReading.read(book);
        return Interview.state(a, journals, Fixtures.devSetting(), DecisionLog.empty());
    }

    private static Interview.State apply(Interview.State s, Decision d) {
        return Interview.state(s.analysis(), s.journals(), s.setting(), s.log().with(d));
    }

    @Test
    void questionsAreRankedWithExactEvidenceAndEffects() {
        Interview.State s = start(Fixtures.devBook());
        List<Question> qs = Interview.questions(s, -1);
        assertEquals(MR_HALE, qs.getFirst().id(), "a name that may belong to the wrong character is asked first");
        for (int i = 1; i < qs.size(); i++) {
            assertTrue(qs.get(i - 1).score() >= qs.get(i).score());
        }
        for (Question q : qs) {
            assertFalse(q.evidence().isEmpty(), q.id());
            for (Evidence e : q.evidence()) {
                assertEquals(CitationCheck.Status.VALID, Citations.verify(s.analysis().book(), e.citation()).status());
            }
            assertTrue(q.explanations().size() >= 2, q.id() + " offers competing explanations");
            q.explanations().forEach(x -> assertTrue(x.effect() != null && !x.effect().changes().isEmpty()));
        }
        Question hale = Interview.find(qs, MR_HALE);
        assertTrue(hale.evidence().stream().map(e -> e.citation().paragraphId()).distinct().count() >= 3,
                "the question shows the name and both candidates' passages");
    }

    @Test
    void correctionChangesOnlyTheRetrospectiveAndIsReversible() {
        Interview.State s = start(Fixtures.devBook());
        Question q = Interview.find(Interview.questions(s, 0), MR_HALE);
        // Chosen by what it says, not by position: since F3 (LIT-002A) Edith Hale is also offered, because
        // the title "Mr." no longer rules anyone out.
        String father = q.explanations().stream().filter(x -> x.text().endsWith("is Arthur Hale")).findFirst().orElseThrow().id();
        Decision d1 = Interview.decide(s, q, Decision.Type.CORRECT, father, null, "the father, not the son");
        Interview.State s1 = apply(s, d1);
        assertEquals(MentionLink.Status.LINKED, s1.view().mentions().get("m:ch3.p3:1-9").status());
        assertEquals("Arthur Hale", s1.view().identity().label(s1.view().mentions().get("m:ch3.p3:1-9").entity()));
        assertTrue(s1.view().reinterpretations().stream().anyMatch(r -> r.kind() == Reinterpretation.Kind.MENTION_RESOLVED
                && r.cause().equals("AUTHOR")));
        assertFalse(Interview.questions(s1, 0).stream().anyMatch(x -> x.id().equals(MR_HALE)), "answered questions close");
        assertEquals(s.analysis().book().revision(), s1.analysis().book().revision(), "the source is never changed");

        Decision revoke = Interview.revoke(s1, d1.id(), "reconsidering");
        Interview.State s2 = apply(s1, revoke);
        assertEquals(DecisionLog.Status.REVOKED, s2.replay().status().get(d1.id()));
        assertEquals(Json.write(s.view().toJson()), Json.write(s2.view().toJson()), "revoking restores the earlier view");
        assertTrue(Interview.questions(s2, 0).stream().anyMatch(x -> x.id().equals(MR_HALE)));
    }

    @Test
    void laterAnswerSupersedesAndDeliberateAmbiguityStaysUnresolved() {
        Interview.State s = start(Fixtures.devBook());
        Question q = Interview.find(Interview.questions(s, 0), NOT_TONIGHT);
        Decision d1 = Interview.decide(s, q, Decision.Type.CONFIRM, null, null, "");
        Interview.State s1 = apply(s, d1);
        assertEquals(MentionLink.Status.LINKED, s1.view().speakers().get("q:ch3.p8:64-76").status());
        Question again = Interview.questions(s, 0).stream().filter(x -> x.id().equals(NOT_TONIGHT)).findFirst().orElseThrow();
        Decision d2 = Interview.decide(s1, again, Decision.Type.DELIBERATELY_AMBIGUOUS, null, null, "both could say it");
        Interview.State s2 = apply(s1, d2);
        assertEquals(DecisionLog.Status.SUPERSEDED, s2.replay().status().get(d1.id()));
        assertEquals(DecisionLog.Status.INTENTIONAL, s2.replay().status().get(d2.id()));
        assertEquals(MentionLink.Status.AMBIGUOUS, s2.view().speakers().get("q:ch3.p8:64-76").status());
        assertFalse(Interview.questions(s2, 0).stream().anyMatch(x -> x.id().equals(NOT_TONIGHT)));
    }

    @Test
    void deferKeepsAskingLower() {
        Interview.State s = start(Fixtures.devBook());
        Question q = Interview.find(Interview.questions(s, 0), MR_HALE);
        Interview.State s1 = apply(s, Interview.decide(s, q, Decision.Type.DEFER, null, null, "later"));
        Question deferred = Interview.find(Interview.questions(s1, 0), MR_HALE);
        assertEquals("DEFERRED", deferred.status());
        assertTrue(deferred.score() < q.score());
    }

    @Test
    void confirmOnlyAcceptsTheLeadingExplanation() {
        Interview.State s = start(Fixtures.devBook());
        Question q = Interview.find(Interview.questions(s, 0), MR_HALE);
        assertThrows(IllegalArgumentException.class, () -> Interview.decide(s, q, Decision.Type.CONFIRM, "x2", null, ""));
    }

    @Test
    void logReplaysDeterministicallyFromJsonl(@TempDir Path dir) throws Exception {
        Interview.State s = start(Fixtures.devBook());
        Path log = dir.resolve("decisions.jsonl");
        Decision d1 = Interview.decide(s, Interview.find(Interview.questions(s, 0), MR_HALE), Decision.Type.CORRECT, "x2", null,
                "");
        DecisionLog.append(log, d1);
        Interview.State s1 = apply(s, d1);
        Decision d2 = Interview.decide(s1, Interview.find(Interview.questions(s1, 0), SPELLING), Decision.Type.CONFIRM, null,
                null, "");
        DecisionLog.append(log, d2);
        assertThrows(IllegalStateException.class, () -> DecisionLog.append(log, d2), "out-of-sequence append is refused");
        DecisionLog read = DecisionLog.read(log);
        assertEquals(2, read.size());
        assertEquals(Json.write(d1.toJson()), Json.write(read.decisions().getFirst().toJson()));
        Interview.State x = Interview.state(s.analysis(), s.journals(), s.setting(), read);
        Interview.State y = Interview.state(Analyzer.analyze(s.analysis().book()), FirstReading.read(s.analysis().book()),
                s.setting(), DecisionLog.read(log));
        assertEquals(Json.write(x.view().toJson()), Json.write(y.view().toJson()));
        assertEquals(2, Files.readAllLines(log).size(), "the log only grows");
    }

    @Test
    void editingCitedTextMakesOnlyAffectedDecisionsStale() {
        Book book = Fixtures.devBook();
        Interview.State s = start(book);
        Decision hale = Interview.decide(s, Interview.find(Interview.questions(s, 0), MR_HALE), Decision.Type.CORRECT, "x2",
                null, "");
        Interview.State s1 = apply(s, hale);
        Decision spelling = Interview.decide(s1, Interview.find(Interview.questions(s1, 0), SPELLING), Decision.Type.CONFIRM,
                null, null, "");
        Interview.State s2 = apply(s1, spelling);
        assertTrue(s2.view().identity().same("e:ch3.p1:0-5", "e:ch1.p1:0-10"), "Marra is Mara after the typo answer");

        Book edited = book.withParagraphText("ch3.p3", "“Mr. Hale wants the survey done before the thaw,” Zoë said.");
        Interview.State replayed = Interview.state(Analyzer.analyze(edited), FirstReading.read(edited), Fixtures.devSetting(),
                s2.log());
        assertEquals(DecisionLog.Status.STALE, replayed.replay().status().get(hale.id()));
        assertTrue(replayed.replay().reasons().get(hale.id()).contains("ch3.p3"));
        assertEquals(DecisionLog.Status.ACTIVE, replayed.replay().status().get(spelling.id()), "unrelated decision survives");
        assertTrue(replayed.view().identity().same("e:ch3.p1:0-5", "e:ch1.p1:0-10"));
        assertTrue(Interview.questions(replayed, 0).stream().anyMatch(x -> x.id().equals(MR_HALE)),
                "the stale question is asked again");
    }

    @Test
    void noIdentityIsApprovedWithoutTheAuthor() {
        Interview.State s = start(Fixtures.devBook());
        assertTrue(s.analysis().cast().proposals().stream().allMatch(p -> p.status().equals("PROPOSED")));
        assertTrue(s.view().identity().applied().stream().noneMatch(a -> a.source() == IdentityView.Source.AUTHOR));
        assertTrue(s.view().identity().applied().stream().filter(IdentityView.Assertion::same)
                .allMatch(a -> a.source() == IdentityView.Source.TEXT || a.source() == IdentityView.Source.SETTING),
                "every merge in the view is a narrator statement or a setting alias, each listed");
    }

    @Test
    void findingAnswersDismissOrKeep() {
        Interview.State s = start(Fixtures.devBook());
        Question travel = Interview.questions(s, 0).stream().filter(q -> q.kind() == Question.Kind.FINDING
                && q.id().startsWith("Q:travel:")).findFirst().orElseThrow();
        Interview.State dismissed = apply(s, Interview.decide(s, travel, Decision.Type.CORRECT, "intended", null, ""));
        String findingId = travel.id().substring(2);
        assertFalse(dismissed.view().findings().stream().map(Finding::id).anyMatch(findingId::equals));
        Interview.State kept = apply(s, Interview.decide(s, travel, Decision.Type.CONFIRM, null, null, ""));
        assertTrue(kept.view().findings().stream().map(Finding::id).anyMatch(findingId::equals));
        assertEquals(Map.of(findingId, "ACKNOWLEDGED"), Map.of(findingId, kept.replay().knowledge().resolutions().get(findingId)));
    }
}
