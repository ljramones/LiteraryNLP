package com.example.novelist.v2;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.dynamisengine.literarynlp.assessment.Assessments;
import org.dynamisengine.literarynlp.assessment.AuthorInterview;
import org.dynamisengine.literarynlp.assessment.RecordedReading;
import org.dynamisengine.literarynlp.assessment.SealedAssessment;
import org.dynamisengine.literarynlp.contract.Outcome;
import org.dynamisengine.literarynlp.journal.JournalStore;
import org.dynamisengine.literarynlp.provider.ProviderPlan;
import org.dynamisengine.literarynlp.provider.RulesAnalyzerProvider;
import org.dynamisengine.literarynlp.run.FirstReadingRun;
import org.dynamisengine.literarynlp.run.ScopedCache;
import org.dynamisengine.literarynlp.run.Workspace;
import org.dynamisengine.literarynlp.scope.Projection;
import org.dynamisengine.literarynlp.scope.Scope;
import org.dynamisengine.literarynlp.scope.SourceSnapshot;

/**
 * A complete 0.2.0 session from outside the library: open a source, read it with Core, seal and deliver
 * a recorded assessment, then ask the first interview question. Run on the module path:
 * {@code java --module-path <classes>:<jar> -m com.example.novelist.v2/com.example.novelist.v2.Session <fixtures/lit002>}.
 */
public final class Session {
    private Session() {
    }

    /** Runs the session; exits 1 when an expectation fails. */
    public static void main(String[] args) throws Exception {
        Path root = Path.of(args[0]);
        SourceSnapshot source = SourceSnapshot.load(root.resolve("orr-kel")).value();
        Projection p = Projection.project(source, Scope.retrospective(source.manifest())).value();
        FirstReadingRun.Result core = FirstReadingRun.run(Workspace.of(source),
                Scope.firstReading(source.manifest(), "v2/c1"), ProviderPlan.core(), List.of(new RulesAnalyzerProvider()), 1,
                new ScopedCache()).value();
        System.out.println("core: " + core.journals().size() + " journals, " + core.questions().size() + " evidence questions");
        Path dir = Files.createTempDirectory("novelist-v2-");
        JournalStore store = JournalStore.open(dir.resolve("store")).value();
        expect(Assessments.gate(store.entries(), p) instanceof Outcome.Refused<SealedAssessment>, "no reader: gate refuses");
        RecordedReading reading = RecordedReading.parse(Files.readAllBytes(root.resolve("recorded-reading-orr-kel.json")))
                .value();
        SealedAssessment a = Assessments.seal(p, reading, source.manifest()).value();
        Assessments.store(store, a);
        expect(Assessments.gate(store.entries(), p) instanceof Outcome.Refused<SealedAssessment>, "sealed only: gate refuses");
        Assessments.present(store, a, "novelist-v2");
        AuthorInterview interview = AuthorInterview.open(JournalStore.open(dir.resolve("store")).value(), p, s -> s).value();
        AuthorInterview.Asked q = interview.current().orElseThrow();
        System.out.println("first question: " + q.text());
        expect(q.questionId().equals("q1"), "the first question is q1");
        System.out.println("session ok");
    }

    private static void expect(boolean ok, String what) {
        if (!ok) {
            System.err.println("expectation failed: " + what);
            System.exit(1);
        }
    }
}
