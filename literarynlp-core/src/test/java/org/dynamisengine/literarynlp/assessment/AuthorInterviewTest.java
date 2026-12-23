package org.dynamisengine.literarynlp.assessment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;
import org.dynamisengine.literarynlp.contract.Outcome;
import org.dynamisengine.literarynlp.contract.Status;
import org.dynamisengine.literarynlp.journal.Commit;
import org.dynamisengine.literarynlp.journal.Entry;
import org.dynamisengine.literarynlp.journal.JournalStore;
import org.dynamisengine.literarynlp.revision.Ledger;
import org.dynamisengine.literarynlp.revision.Topic;
import org.dynamisengine.literarynlp.scope.Projection;
import org.dynamisengine.literarynlp.scope.SourceSnapshot;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** AD-02 / INT-03 / INT-06 / Q10: one question at a time, exact words, echoes, suppression, closure. */
class AuthorInterviewTest {
    static final UnaryOperator<String> ALIAS = s -> s.equals("o:orrs-ring") ? "o:copper-ring" : s;
    static final Topic SAW_IT = new Topic("riverlands", "reader-inference", List.of("o:kel-i-saw-it"), "event identifiable");
    static final Topic RINGS = new Topic("riverlands", "identity", List.of("o:copper-ring", "o:promised-ring"), "same object");
    static final Topic RINGS_BY_ALIAS = new Topic("riverlands", "identity", List.of("o:orrs-ring", "o:promised-ring"),
            "same object");

    @TempDir
    Path tmp;

    Path dir;
    SourceSnapshot source;
    Projection projection;
    long sealedAt;

    @BeforeEach
    void presentTheAssessment() throws IOException {
        dir = tmp.resolve("store");
        source = OrrKel.snapshot();
        projection = OrrKel.retrospective(source);
        JournalStore store = JournalStore.open(dir).value();
        SealedAssessment a = OrrKel.sealed();
        sealedAt = Assessments.store(store, a).value().receipt().sequence();
        assertEquals(Status.CONFLICT, ((Outcome.Refused<AuthorInterview>) AuthorInterview.open(store, projection, ALIAS))
                .status(), "no interview before presentation");
        Assessments.present(store, a, "test-consumer");
    }

    private AuthorInterview session() throws IOException {
        return AuthorInterview.open(JournalStore.open(dir).value(), projection, ALIAS).value();
    }

    private static List<String> ids(List<AuthorInterview.Asked> asked) {
        return asked.stream().map(AuthorInterview.Asked::questionId).toList();
    }

    private static List<String> withheld(List<AuthorInterview.Withheld> w) {
        return w.stream().map(AuthorInterview.Withheld::questionId).toList();
    }

    private static String id(Outcome<Commit> c) {
        return c.value().receipt().entryId();
    }

    @Test
    void oneQuestionAtATimeWithParaphrasesAndAliasesFolded() throws IOException {
        AuthorInterview s = session();
        AuthorInterview.Agenda a = s.agenda();
        assertEquals(List.of("q1", "q2", "q4", "q5", "q6"), ids(a.waiting()));
        assertEquals(List.of("q3", "q7"), withheld(a.suppressed()), "q3 paraphrases q1; q7 asks q2 under an alias");
        assertTrue(a.suppressed().get(1).reason().contains("paraphrase of q2"));
        AuthorInterview.Asked q1 = s.current().orElseThrow();
        assertEquals("q1", q1.questionId());
        assertEquals(3, q1.alternatives().size(), "alternatives are kept with their consequences");
        assertEquals("the only first-person sighting claim by Kel", q1.why());
        assertEquals(sealedAt, q1.discoveredAt(), "time of discovery is the sealing entry");
        Outcome<Commit> wrong = s.answer("q2", "Yes", "same", null);
        assertEquals(Status.CONFLICT, ((Outcome.Refused<Commit>) wrong).status());
    }

    @Test
    void exactFreeAnswersAndAnIgnoredEchoIsNeverApproval() throws IOException {
        AuthorInterview s = session();
        String words = "Not yet \u2014 the reader should only suspect it, and Kel\u2019s guilt stays off the page.";
        String d = id(s.answer("q1", words, null, "open"));
        s = session();
        AuthorInterview.Recall r = s.recall(SAW_IT);
        AuthorInterview.Answer ans = r.answers().getFirst();
        assertEquals(words, ans.words(), "the author's words are kept exactly");
        assertNull(ans.adopted(), "an echo the author ignored is not a classification");
        assertEquals("open", ans.echo());
        assertEquals(List.of(), ans.rejected(), "nothing is rejected while the answer is unclassified");
        assertEquals("q2", s.current().orElseThrow().questionId());
        assertTrue(withheld(s.agenda().suppressed()).contains("q4"), "a dependent of the answered topic is suppressed");
        assertEquals(Status.INVALID_INPUT, ((Outcome.Refused<Commit>) s.answer("q2", "Hm", "neither", null)).status());
        s.answer("q2", "Neither: it is Kel\u2019s mother\u2019s ring.", null, null);
        assertEquals(Status.INVALID_INPUT, ((Outcome.Refused<Commit>) s.classify(d, "unheard-of")).status());
        s.classify(d, "open");
        AuthorInterview.Answer adopted = session().recall(SAW_IT).answers().getFirst();
        assertEquals("open", adopted.adopted().id());
        assertEquals(List.of("cutting", "other"), adopted.rejected().stream().map(AuthorInterview.Alternative::id).toList(),
                "rejected alternatives are retrievable once the author adopts one");
        assertEquals("Neither: it is Kel\u2019s mother\u2019s ring.", session().recall(RINGS_BY_ALIAS).answers().getFirst().words(),
                "an answer outside the suggested choices is kept, and found under an alias");
    }

    @Test
    void skipDeferStopAndResumeAfterRestart() throws IOException {
        AuthorInterview s = session();
        s.defer("q1", "ask me after the others");
        assertEquals("q2", s.current().orElseThrow().questionId());
        s.skip("q2");
        assertEquals("q4", s.current().orElseThrow().questionId(), "q4 waits on q1, which is deferred, not settled");
        s.stop();
        assertTrue(s.agenda().stopped());
        AuthorInterview resumed = session();
        assertEquals("q4", resumed.current().orElseThrow().questionId(), "a new session resumes at the same question");
        assertEquals(List.of("q2"), withheld(resumed.agenda().skipped()));
        resumed.answer("q4", "Yes, in chapter nine.", null, null);
        assertTrue(!resumed.agenda().stopped(), "answering resumes the interview");
        resumed.answer("q5", "No.", null, null);
        resumed.answer("q6", "No.", null, null);
        assertEquals("q1", resumed.current().orElseThrow().questionId(), "deferred questions come back last");
        resumed.ambiguous("q1", "Leave it open on purpose.");
        assertTrue(resumed.current().isEmpty());
        assertEquals("DELIBERATELY_AMBIGUOUS", resumed.recall(SAW_IT).answers().getFirst().action());
    }

    @Test
    void closureSurvivesAliasesRestartsAndRevisionsAndOnlyTheAuthorReopens() throws IOException {
        AuthorInterview s = session();
        s.ambiguous("q1", "Leave it open.");
        s.close("q2", "The rings are different; do not ask again.");
        AuthorInterview.Agenda a = s.agenda();
        assertEquals(List.of("q5"), ids(a.waiting()), "unrelated issues continue");
        assertEquals(List.of("q6"), withheld(a.quarantined()), "an uncertain overlap with a closed topic is quarantined");
        assertTrue(a.suppressed().stream().anyMatch(w -> w.questionId().equals("q7") && w.reason().startsWith("topic closed")),
                "the alias question stays closed");
        assertEquals(Status.INVALID_INPUT,
                ((Outcome.Refused<Commit>) s.reopen(RINGS, "assistant", "new evidence")).status(),
                "only the author may reopen");

        SourceSnapshot revised = source.withItemText("v2/c1", ("The guild ledger listed two ferrymen, both signed \u2018Ash\u2019.\n"
                + "Orr admitted inventing the story about the rope.\n").getBytes(StandardCharsets.UTF_8));
        Projection p2 = OrrKel.retrospective(revised);
        JournalStore store = JournalStore.open(dir).value();
        assertEquals(Status.STALE, ((Outcome.Refused<AuthorInterview>) AuthorInterview.open(store, p2, ALIAS)).status());
        RecordedReading r = OrrKel.reading();
        RecordedReading reread = new RecordedReading(new RecordedReading.Reader("another-recorded-reader", "2", "RECORDED"),
                r.settings(), true,
                Map.of("manifest", revised.manifest().digest().wire(), "view", "RETROSPECTIVE"), r.entries());
        SealedAssessment second = Assessments.seal(p2, reread, revised.manifest()).value();
        Assessments.store(store, second);
        Assessments.present(store, second, "test-consumer");
        AuthorInterview after = AuthorInterview.open(JournalStore.open(dir).value(), p2, ALIAS).value();
        assertEquals(second.id(), after.assessment().id());
        AuthorInterview.Agenda b = after.agenda();
        assertEquals(List.of("q5"), ids(b.waiting()), "closure and settled answers survive the revision and a new reader");
        assertEquals(Ledger.Discussion.CLOSED, after.recall(RINGS_BY_ALIAS).discussion());
        assertEquals("The rings are different; do not ask again.", after.recall(RINGS).closeReason());
        after.reopen(RINGS_BY_ALIAS, Ledger.AUTHOR, "Chapter 12 changes this.");
        AuthorInterview.Agenda c = after.agenda();
        assertEquals(List.of("q2", "q5", "q6"), ids(c.waiting()), "a reopened topic is asked again; its overlap is released");
        assertEquals(sealedAt, c.waiting().getFirst().discoveredAt(), "discovery time is the first reading that raised it");
    }

    @Test
    void anIdeaIsKeptVerbatimAndAReopenedAnswerSupersedes() throws IOException {
        AuthorInterview s = session();
        String first = id(s.answer("q1", "The cutting.", "cutting", null));
        String idea = id(s.idea("What if the mare belonged to Ash?"));
        Entry e = JournalStore.open(dir).value().entries().stream().filter(x -> x.entryId().equals(idea)).findFirst()
                .orElseThrow();
        assertEquals(List.of("What if the mare belonged to Ash?", "UNCLASSIFIED"),
                List.of(e.body().get("words"), e.body().get("status")));
        assertEquals("q2", s.current().orElseThrow().questionId(), "an idea neither asks nor answers anything");
        s.reopen(SAW_IT, Ledger.AUTHOR, "I changed my mind");
        assertEquals("q1", s.current().orElseThrow().questionId());
        s.answer("q1", "Something else: the theft of the mare.", "other", null);
        AuthorInterview.Recall r = session().recall(SAW_IT);
        assertEquals(List.of(Ledger.Authority.SUPERSEDED, Ledger.Authority.ACTIVE),
                r.answers().stream().map(AuthorInterview.Answer::authority).toList());
        assertEquals(first, r.answers().getFirst().decision());
        assertEquals(List.of("cutting", "open"), r.answers().get(1).rejected().stream()
                .map(AuthorInterview.Alternative::id).toList());
        assertInstanceOf(Outcome.Complete.class, s.stop());
    }

    @Test
    void everyKindOfResponseKeepsTheAuthorsClassificationAndNothingIsInferred() throws IOException {
        AuthorInterview s = session();
        s.respond("q1", AuthorInterview.Action.REJECT, "None of these: it is the storm.", null,
                AuthorInterview.Concerns.READER_INFERENCE, null);
        assertEquals(Status.INVALID_INPUT, ((Outcome.Refused<Commit>) s.respond("q2", AuthorInterview.Action.REJECT, "x", "same",
                null, null)).status(), "a rejection cannot adopt a suggestion");
        s.respond("q2", AuthorInterview.Action.CONFIRM, "Yes.", null, AuthorInterview.Concerns.WORLD_TRUTH, null);
        Topic ashRing = new Topic("riverlands", "identity", List.of("o:ash-ring", "o:copper-ring"), "same object");
        assertTrue(s.recall(ashRing).answers().isEmpty(), "no other topic is settled by inference");
        assertEquals("q5", s.current().orElseThrow().questionId());
        s.respond("q5", AuthorInterview.Action.INTENTIONAL_INCONSISTENCY, "The mane changes colour on purpose.", null,
                AuthorInterview.Concerns.DEPICTION_PREFERENCE, null);
        AuthorInterview after = session();
        AuthorInterview.Answer rej = after.recall(SAW_IT).answers().getFirst();
        assertEquals(List.of("REJECT", "READER_INFERENCE"), List.of(rej.action(), rej.concerns().name()));
        assertEquals(List.of("cutting", "other", "open"), rej.rejected().stream().map(AuthorInterview.Alternative::id).toList());
        AuthorInterview.Answer conf = after.recall(RINGS).answers().getFirst();
        assertEquals(List.of("same", "WORLD_TRUTH"), List.of(conf.adopted().id(), conf.concerns().name()),
                "CONFIRM adopts the leading suggestion");
        AuthorInterview.Answer inc = after.recall(new Topic("riverlands", "detail", List.of("o:mare"), "significance"))
                .answers().getFirst();
        assertEquals(List.of("INTENTIONAL_INCONSISTENCY", "DEPICTION_PREFERENCE"), List.of(inc.action(), inc.concerns().name()));
        assertTrue(after.current().isEmpty());
    }

    @Test
    void suppliedAndCorrectedAnswersAndAnUnstatedClassificationStaysUnclassified() throws IOException {
        AuthorInterview s = session();
        s.respond("q1", AuthorInterview.Action.SUPPLY, "Kel saw it from the bridge in chapter nine.", null,
                AuthorInterview.Concerns.FUTURE_PLAN, null);
        s.respond("q2", AuthorInterview.Action.CORRECT, "No.", "different", AuthorInterview.Concerns.CHARACTER_BELIEF, null);
        s.answer("q5", "Maybe.", null, "detail matters");
        AuthorInterview after = session();
        assertEquals("FUTURE_PLAN", after.recall(SAW_IT).answers().getFirst().concerns().name());
        assertEquals("different", after.recall(RINGS).answers().getFirst().adopted().id());
        AuthorInterview.Answer plain = after.recall(new Topic("riverlands", "detail", List.of("o:mare"), "significance"))
                .answers().getFirst();
        assertEquals(List.of("ANSWER", "UNCLASSIFIED"), List.of(plain.action(), plain.concerns().name()),
                "silence after a suggested classification is never approval");
    }

    @Test
    void aCleanReadingCanEndWithoutAnyQuestion() throws IOException {
        Path other = tmp.resolve("clean");
        JournalStore store = JournalStore.open(other).value();
        RecordedReading r = OrrKel.reading();
        RecordedReading noQuestions = r.withEntries(r.entries().stream().filter(e -> !e.kind().equals("question")).toList(),
                true);
        SealedAssessment a = Assessments.seal(projection, noQuestions, source.manifest()).value();
        Assessments.store(store, a);
        Assessments.present(store, a, "test-consumer");
        AuthorInterview s = AuthorInterview.open(store, projection, ALIAS).value();
        assertTrue(s.current().isEmpty(), "no quota: nothing is asked when the reading raises nothing");
    }

    @Test
    void burdenIsCountedFromTheJournalWithTheAuthorsVerdicts() throws IOException {
        AuthorInterview s = session();
        AuthorInterview.Burden b0 = s.burden();
        assertEquals(List.of(7, 5, 2, 0, 0), List.of(b0.raised(), b0.waiting(), b0.suppressed(), b0.answered(), b0.skipped()));
        s.answer("q1", "Not yet.", null, "open");
        s.skip("q2");
        s.feedback("q1", AuthorInterview.Feedback.USEFUL, "good catch");
        s.feedback("q2", AuthorInterview.Feedback.NUISANCE, "obvious");
        s.feedback(null, AuthorInterview.Feedback.MISSED_PROBLEM, "the mare changes colour and nobody asked");
        assertEquals(Status.INVALID_INPUT, ((Outcome.Refused<Commit>) s.feedback("q9", AuthorInterview.Feedback.USEFUL, ""))
                .status());
        assertEquals(Status.INVALID_INPUT, ((Outcome.Refused<Commit>) s.feedback("q1", AuthorInterview.Feedback.MISSED_PROBLEM,
                "")).status());
        s.idea("Ash could own the mare.");
        s.stop();
        AuthorInterview.Burden b = session().burden();
        assertEquals(List.of(1, 1, 1, 1, 1), List.of(b.answered(), b.unclassified(), b.skipped(), b.stops(), b.ideas()));
        assertEquals(Map.of(AuthorInterview.Feedback.USEFUL, 1, AuthorInterview.Feedback.NUISANCE, 1,
                AuthorInterview.Feedback.MISSED_PROBLEM, 1), b.verdicts());
        assertEquals("q5", session().current().orElseThrow().questionId(), "feedback neither asks nor answers anything");
    }
}
