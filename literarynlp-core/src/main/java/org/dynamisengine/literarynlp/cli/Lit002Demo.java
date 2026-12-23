package org.dynamisengine.literarynlp.cli;

import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;
import org.dynamisengine.literarynlp.assessment.Assessments;
import org.dynamisengine.literarynlp.assessment.AuthorInterview;
import org.dynamisengine.literarynlp.assessment.IdentityCorrection;
import org.dynamisengine.literarynlp.assessment.RecordedReading;
import org.dynamisengine.literarynlp.assessment.SealedAssessment;
import org.dynamisengine.literarynlp.cast.CastEntity;
import org.dynamisengine.literarynlp.contract.CanonicalJson;
import org.dynamisengine.literarynlp.contract.Outcome;
import org.dynamisengine.literarynlp.editorial.Setting;
import org.dynamisengine.literarynlp.interview.DecisionLog;
import org.dynamisengine.literarynlp.interview.Interview;
import org.dynamisengine.literarynlp.interview.Question;
import org.dynamisengine.literarynlp.journal.AppendRequest;
import org.dynamisengine.literarynlp.journal.Cancellation;
import org.dynamisengine.literarynlp.journal.Commit;
import org.dynamisengine.literarynlp.journal.Entry;
import org.dynamisengine.literarynlp.journal.JournalStore;
import org.dynamisengine.literarynlp.provider.ImportAdmission;
import org.dynamisengine.literarynlp.provider.ImportProvenance;
import org.dynamisengine.literarynlp.provider.ProviderPlan;
import org.dynamisengine.literarynlp.provider.RulesAnalyzerProvider;
import org.dynamisengine.literarynlp.revision.Ledger;
import org.dynamisengine.literarynlp.revision.RevisionHistory;
import org.dynamisengine.literarynlp.revision.Topic;
import org.dynamisengine.literarynlp.run.FirstReadingRun;
import org.dynamisengine.literarynlp.run.ScopedCache;
import org.dynamisengine.literarynlp.run.Workspace;
import org.dynamisengine.literarynlp.scope.Projection;
import org.dynamisengine.literarynlp.scope.Scope;
import org.dynamisengine.literarynlp.scope.SourceSnapshot;
import org.dynamisengine.literarynlp.span.ItemSpan;
import org.dynamisengine.literarynlp.span.TextItem;

/**
 * The LIT-002 acceptance scenario (06) as one command over a disposable directory. It uses the invented
 * Orr/Kel story (02 §3) packaged in the jar and a <em>recorded</em> literary reading: the recording proves
 * the workflow only and is never a measurement of reading quality. Author inputs are scripted and
 * labelled as such. Each step prints its observations; the exit code is 0 only when all of them hold.
 */
final class Lit002Demo {
    private static final String RES = "lit002/";
    private static final List<String> SOURCE_FILES = List.of("manifest.json", "v1-c1.txt", "v1-c2.txt", "v2-c1.txt",
            "note-1.txt");
    private static final List<String> PRIVATE = List.of("NOTE-CANARY-2X", "GAP-TITLE-CANARY-4R", "GAP-SYNOPSIS-CANARY-8M");
    static final String REPLY = "Kel saw the severed rope later. I want the first reading to suggest a lie.";
    private static final String CLUE = "\u201CI saw it,\u201D said Kel.";
    private static final Topic SAW_IT = new Topic("riverlands", "reader-inference", List.of("o:kel-i-saw-it"),
            "event identifiable");

    private final Path work;
    private final PrintStream out;
    private int failed;
    private int checks;

    private Lit002Demo(Path work, PrintStream out) {
        this.work = work;
        this.out = out;
    }

    /** Runs the scenario in {@code work}, which must be empty or absent. */
    static int run(Path work, PrintStream out) throws IOException {
        return new Lit002Demo(work, out).all();
    }

    private void step(int n, String title) {
        out.println();
        out.println("Step " + n + " \u00B7 " + title);
    }

    private void say(String s) {
        out.println("        " + s);
    }

    private void check(boolean ok, String observation) {
        checks++;
        out.println((ok ? "  ok    " : "  FAIL  ") + observation);
        if (!ok) {
            failed++;
        }
    }

    private static byte[] resource(String name) throws IOException {
        try (InputStream in = Lit002Demo.class.getResourceAsStream(RES + name)) {
            if (in == null) {
                throw new IOException("missing packaged fixture " + name);
            }
            return in.readAllBytes();
        }
    }

    private static Map<String, TextItem> items(Projection p) {
        Map<String, TextItem> m = new LinkedHashMap<>();
        p.items().forEach(i -> m.put(i.text().key(), i.text()));
        return m;
    }

    private static String allBytes(Path dir) throws IOException {
        StringBuilder sb = new StringBuilder();
        try (Stream<Path> s = Files.walk(dir)) {
            for (Path f : s.filter(Files::isRegularFile).toList()) {
                sb.append(new String(Files.readAllBytes(f), StandardCharsets.ISO_8859_1));
            }
        }
        return sb.toString();
    }

    private static void copy(Path from, Path to) throws IOException {
        try (Stream<Path> s = Files.walk(from)) {
            for (Path p : s.toList()) {
                Path t = to.resolve(from.relativize(p).toString());
                if (Files.isDirectory(p)) {
                    Files.createDirectories(t);
                } else {
                    Files.copy(p, t);
                }
            }
        }
    }

    private static String utf8InLatin1(String s) {
        return new String(s.getBytes(StandardCharsets.UTF_8), StandardCharsets.ISO_8859_1);
    }

    private int all() throws IOException {
        if (Files.exists(work)) {
            try (Stream<Path> s = Files.list(work)) {
                if (s.findAny().isPresent()) {
                    throw new IllegalArgumentException("the demo directory must be empty");
                }
            }
        }
        Path sourceDir = work.resolve("source");
        Files.createDirectories(sourceDir);
        for (String f : SOURCE_FILES) {
            Files.write(sourceDir.resolve(f), resource("orr-kel/" + f));
        }
        String sourceBefore = allBytes(sourceDir);
        out.println("LiteraryNLP 0.2.0 \u00B7 LIT-002 acceptance scenario");
        out.println("Invented source (02 \u00A73); a RECORDED reading (workflow proof only); author inputs are SCRIPTED.");

        // ---------------------------------------------------------------------------------------- 1
        step(1, "Open a disposable source with a visible unwritten gap and an excluded note");
        SourceSnapshot src = SourceSnapshot.load(sourceDir).value();
        Projection p = Projection.project(src, Scope.retrospective(src.manifest())).value();
        say("manifest items " + src.manifest().items().size() + "; visible " + p.items().size() + " prose items, "
                + p.gaps().size() + " gap(s) " + p.gaps().stream().map(g -> g.kind().name()).toList()
                + "; coverage complete=" + p.coverage().complete());
        check(p.items().size() == 3 && p.gaps().size() == 1 && p.gaps().getFirst().kind() == Projection.GapKind.UNWRITTEN,
                "three written chapters are visible and the unwritten chapter is a content-free gap");
        check(p.coverage().complete(), "coverage is complete for the written text");
        FirstReadingRun.Result core = FirstReadingRun.run(Workspace.of(src),
                Scope.firstReading(src.manifest(), "v2/c1"), ProviderPlan.core(), List.of(new RulesAnalyzerProvider()), 1,
                new ScopedCache()).value();
        StringBuilder visible = new StringBuilder(CanonicalJson.writeString(p.canonical()));
        visible.append(new String(ImportAdmission.exportBytes(p), StandardCharsets.UTF_8));
        core.channels().values().forEach(b -> visible.append(new String(b, StandardCharsets.UTF_8)));
        check(PRIVATE.stream().noneMatch(c -> visible.toString().contains(c)),
                "no note contents, gap title or gap synopsis in the projection, export or any reader channel");

        // ---------------------------------------------------------------------------------------- 2
        step(2, "Offer a whole-work import at an earlier cutoff");
        Projection prefix = Projection.project(src, Scope.firstReading(src.manifest(), "v1/c2")).value();
        ImportProvenance whole = ImportAdmission.provenanceFor(p, "booknlp:1.0.7");
        Outcome<Projection> admitted = ImportAdmission.admit(prefix, ProviderPlan.core().trusting("booknlp:1.0.7"), whole);
        say("admission: " + admitted);
        check(admitted instanceof Outcome.Refused<Projection>, "an import made from the whole work is rejected for the prefix");
        SourceSnapshot changedEnding = src.withItemText("v2/c1",
                "Orr told the truth about the rope.\n".getBytes(StandardCharsets.UTF_8));
        Map<String, byte[]> a = firstReading(src, "v1/c2");
        Map<String, byte[]> b = firstReading(changedEnding, "v1/c2");
        boolean same = a.keySet().equals(b.keySet())
                && a.keySet().stream().allMatch(k -> java.util.Arrays.equals(a.get(k), b.get(k)));
        check(same, "the prefix reading is byte-identical under a changed ending (" + a.size() + " channels)");

        // ---------------------------------------------------------------------------------------- 3
        step(3, "Run Core alone");
        Projection cp = core.projection();
        org.dynamisengine.literarynlp.source.Book coreBook = cp.toBook();
        int cited = 0;
        int verified = 0;
        for (org.dynamisengine.literarynlp.cast.Mention m : core.analysis().cast().mentions()) {
            ItemSpan span = cp.span(org.dynamisengine.literarynlp.source.Citations.of(coreBook, m.paragraphId(), m.start(),
                    m.end()));
            Outcome<String> v = span.verify(cp.item(span.item()).text(), true);
            cited++;
            if (v instanceof Outcome.Complete<String> && v.value().equals(m.text())) {
                verified++;
            }
        }
        say("evidence: " + core.journals().size() + " chapter journals, " + core.analysis().cast().entities().size()
                + " characters, " + cited + " cited mentions (" + verified + " verified on the exact source bytes), "
                + core.questions().size() + " evidence questions (none is required: nothing here is ambiguous to the rules)");
        check(core.journals().size() == cp.items().size() && core.channels().get("report").length > 0 && cited > 0
                && verified == cited, "deterministic evidence is available: a journal per visible chapter, an evidence report, "
                + "and every citation verifies on the exact bytes");
        Path storeDir = work.resolve("store");
        JournalStore store = JournalStore.open(storeDir).value();
        Outcome<SealedAssessment> gate = Assessments.gate(store.entries(), p);
        say("interview gate: " + gate);
        check(gate instanceof Outcome.Refused<SealedAssessment> r && r.reason().startsWith("NO_READER"),
                "the literary reading is unavailable, so interpretive questions are refused");
        Interview.State base = Interview.state(core.analysis(), core.journals(), Setting.EMPTY, DecisionLog.empty());
        String[] pair = identityPair(base);
        IdentityCorrection.Preview preview = IdentityCorrection.preview(IdentityCorrection.apply(base, store.entries()),
                store.head(), "riverlands", pair[0], pair[1], false, "SCRIPTED: keep them apart").value();
        say("direct correction preview: " + label(base, pair[0]) + " / " + label(base, pair[1]) + " are different people; "
                + preview.effect().changes().size() + " change(s), " + preview.unchanged() + " unchanged readings");
        Outcome<Commit> corrected = IdentityCorrection.confirm(store, preview);
        check(corrected instanceof Outcome.Complete<Commit>, "a direct correction is permitted without a literary reading");
        String correction = corrected.value().receipt().entryId();

        // ---------------------------------------------------------------------------------------- 4
        step(4, "Load a controlled recorded reading and seal it; restart before delivery");
        RecordedReading reading = RecordedReading.parse(resource("recorded-reading-orr-kel.json")).value();
        SealedAssessment sealed = Assessments.seal(p, reading, src.manifest()).value();
        Assessments.store(store, sealed);
        say("sealed " + sealed.id() + " reader " + sealed.reader().id() + " (" + sealed.reader().kind() + "), "
                + sealed.entries().size() + " entries, seal " + sealed.seal().prefix(16));
        store = JournalStore.open(storeDir).value();
        Outcome<SealedAssessment> blocked = Assessments.gate(store.entries(), p);
        check(blocked instanceof Outcome.Refused<SealedAssessment> r && r.reason().startsWith("NOT_PRESENTED"),
                "after a restart the interview is still blocked: sealed is not delivered");

        // ---------------------------------------------------------------------------------------- 5
        step(5, "Deliver and acknowledge the matching assessment; restart");
        Assessments.present(store, sealed, "literarynlp-demo");
        store = JournalStore.open(storeDir).value();
        UnaryIdentity alias = new UnaryIdentity();
        AuthorInterview interview = AuthorInterview.open(store, p, alias).value();
        AuthorInterview.Asked q = interview.current().orElseThrow();
        say("prompt " + q.questionId() + ": " + q.text());
        q.alternatives().forEach(x -> say("  - " + x.label() + " (" + x.consequence() + ")"));
        say("  (the author may also answer in their own words, or leave it undecided)");
        check(interview.agenda().current().isPresent() && q.questionId().equals("q1"),
                "exactly one eligible prompt appears, from the recorded workflow");
        check(q.alternatives().getFirst().label().equals("Yes, Kel means the cutting of the rope")
                        && q.alternatives().stream().noneMatch(Lit002Demo::claimsWitnessOrLie),
                "the options answer only which event \u2018it\u2019 names; none makes Kel a witness or a liar");
        Path previewDir = work.resolve("preview-cutting");
        copy(storeDir, previewDir);
        JournalStore previewStore = JournalStore.open(previewDir).value();
        int previewBefore = previewStore.entries().size();
        AuthorInterview previewInterview = AuthorInterview.open(previewStore, p, alias).value();
        previewInterview.respond("q1", AuthorInterview.Action.CONFIRM, "SCRIPTED: yes, the cutting", null,
                AuthorInterview.Concerns.UNCLASSIFIED, null).value();
        previewStore = JournalStore.open(previewDir).value();
        AuthorInterview.Answer chosen = AuthorInterview.open(previewStore, p, alias).value().recall(SAW_IT).answers()
                .getFirst();
        say("preview on a copy, choosing the first option: adopted " + chosen.adopted().id() + ", concerns "
                + chosen.concerns() + ", " + (previewStore.entries().size() - previewBefore) + " new entry");
        check(chosen.adopted().id().equals("cutting") && chosen.concerns() == AuthorInterview.Concerns.UNCLASSIFIED
                        && previewStore.entries().size() == previewBefore + 1,
                "choosing the cutting records the referent only: no sighting, witness or world fact is derived");

        // ---------------------------------------------------------------------------------------- 6
        step(6, "Give an unclassified reply, then explicitly close the issue");
        String answer = interview.answer("q1", REPLY, null, "open").value().receipt().entryId();
        interview.closeTopic(SAW_IT, "SCRIPTED: settled for now");
        store = JournalStore.open(storeDir).value();
        interview = AuthorInterview.open(store, p, alias).value();
        AuthorInterview.Recall recall = interview.recall(SAW_IT);
        AuthorInterview.Answer kept = recall.answers().getFirst();
        say("recorded words: \"" + kept.words() + "\"; adopted alternative: " + kept.adopted() + "; echo (unconfirmed): "
                + kept.echo() + "; discussion " + recall.discussion());
        check(REPLY.equals(kept.words()) && kept.adopted() == null && recall.discussion() == Ledger.Discussion.CLOSED,
                "the exact reply is kept, no canon is inferred from the echo, and the issue is closed");
        long mentioning = store.entries().stream().filter(e -> String.valueOf(e.body()).contains("severed rope")).count();
        check(kept.concerns() == AuthorInterview.Concerns.UNCLASSIFIED && mentioning == 1,
                "the reply's two clauses stay one unclassified answer; neither becomes an approved fact");

        // ---------------------------------------------------------------------------------------- 7
        step(7, "Move the cited clue and negate its assertion");
        RevisionHistory history = new RevisionHistory().commit(items(p));
        List<Entry> beforeRevision = store.entries();
        String c2 = "At dawn Kel remembered the storm. The mare beside the gate had a white mane.\n";
        String v2 = "The guild ledger listed two ferrymen. Both had signed as Ash.\n"
                + "Orr admitted inventing the story about the rope.\n";
        SourceSnapshot moved = src.withItemText("v1/c2", c2.getBytes(StandardCharsets.UTF_8))
                .withItemText("v2/c1", (v2 + CLUE + "\n").getBytes(StandardCharsets.UTF_8));
        SourceSnapshot negated = moved.withItemText("v2/c1",
                (v2 + "\u201CI never saw it,\u201D said Kel.\n").getBytes(StandardCharsets.UTF_8));
        Projection pm = Projection.project(moved, Scope.retrospective(moved.manifest())).value();
        Projection pn = Projection.project(negated, Scope.retrospective(negated.manifest())).value();
        history.commit(items(pm)).commit(items(pn));
        Ledger.View afterMove = Ledger.fold(store.entries(), items(pm), history, s -> true);
        Ledger.DecisionState dm = afterMove.decision(answer);
        say("after the move: evidence " + dm.evidence() + ", applicability " + dm.applicability() + ", discussion "
                + dm.discussion() + ", notices " + afterMove.notices().size());
        int written = 0;
        for (Ledger.Notice n : afterMove.notices()) {
            written += record(store, n) ? 1 : 0;
        }
        Ledger.View afterNegation = Ledger.fold(store.entries(), items(pn), history, s -> true);
        Ledger.DecisionState dn = afterNegation.decision(answer);
        say("after the negation: evidence " + dn.evidence() + ", applicability " + dn.applicability() + ", discussion "
                + dn.discussion() + ", reasons " + dn.reasons());
        int noticesNow = afterNegation.notices().size();
        for (Ledger.Notice n : afterNegation.notices()) {
            written += record(store, n) ? 1 : 0;
        }
        for (Ledger.Notice n : afterNegation.notices()) {
            written += record(store, n) ? 1 : 0;
        }
        check(!pn.digest().equals(p.digest()) && Assessments.gate(store.entries(), pn) instanceof Outcome.Refused<?> r
                && r.reason().startsWith("WRONG_REVISION"), "the revision is a new reading branch; the old assessment does not apply to it");
        check(dm.discussion() == Ledger.Discussion.CLOSED && dn.discussion() == Ledger.Discussion.CLOSED,
                "closure is preserved through both revisions");
        check(dm.applicability() == Ledger.Applicability.APPLIED && dn.applicability() == Ledger.Applicability.STALE
                && afterMove.notices().isEmpty() && noticesNow == 1 && written == 1,
                "one notice for the one meaningful transition (negation), none for the move, none duplicated by a retry");
        Ledger.View frozen = Ledger.fold(beforeRevision, items(p), history, s -> true);
        check(frozen.decision(answer).applicability() == Ledger.Applicability.APPLIED && frozen.notices().isEmpty(),
                "the earlier branch reproduces unchanged");

        // ---------------------------------------------------------------------------------------- 8
        step(8, "Retry the same committed action against its original head");
        Outcome<Commit> retried = IdentityCorrection.confirm(store, preview);
        say("retry: " + (retried instanceof Outcome.Complete<Commit> rc ? "complete, replayed " + rc.result().replayed()
                + ", sequence " + rc.result().receipt().sequence() + ", the original correction's entry "
                + rc.result().receipt().entryId().equals(correction) : String.valueOf(retried)));
        check(retried instanceof Outcome.Complete<Commit> c && c.result().replayed()
                && c.result().receipt().entryId().equals(correction), "the same receipt is returned and nothing is duplicated");
        Outcome<Commit> conflicting = store.append(new AppendRequest("identity:" + preview.digest().prefix(32),
                preview.expected(), Ledger.DECISION, Map.of("actor", Ledger.AUTHOR, "answer", "something else")),
                Cancellation.NONE);
        say("conflicting content: " + conflicting);
        check(conflicting instanceof Outcome.Refused<Commit>, "conflicting content under the same retry key is refused");

        // ---------------------------------------------------------------------------------------- 9
        step(9, "On independent copies: archive, revoke, marked purge and marker-free rebuild");
        String reply = utf8InLatin1(REPLY);
        Map<String, String> results = new TreeMap<>();
        for (String mode : List.of("archive", "revoke", "marked-purge", "erase")) {
            Path copyDir = work.resolve("copy-" + mode);
            copy(storeDir, copyDir);
            JournalStore c = JournalStore.open(copyDir).value();
            switch (mode) {
                case "archive" -> append(c, Ledger.ARCHIVE, Ledger.target(answer, "SCRIPTED: keep for the record"));
                case "revoke" -> append(c, Ledger.REVOKE, Ledger.target(answer, "SCRIPTED: withdrawn"));
                case "marked-purge" -> c.purge(Set.of(answer), JournalStore.PurgeMode.MARKED,
                        JournalStore.DependentPolicy.CASCADE, c.head()).value();
                default -> c.purge(Set.of(answer), JournalStore.PurgeMode.ERASE, JournalStore.DependentPolicy.CASCADE,
                        c.head()).value();
            }
            c = JournalStore.open(copyDir).value();
            Ledger.Scan sc = Ledger.scan(c.entries(), s -> s);
            boolean words = allBytes(copyDir).contains(reply);
            String state = mode + ": " + c.entries().size() + " entries, answer "
                    + (sc.authority().containsKey(answer) ? sc.authority().get(answer)
                    + (Boolean.TRUE.equals(sc.archived().get(answer)) ? " (archived)" : "") : "absent")
                    + ", reply text " + (words ? "present" : "absent from every managed file")
                    + ", correction " + sc.authority().get(correction);
            say(state);
            results.put(mode, state);
            check(sc.authority().get(correction) == Ledger.Authority.ACTIVE, mode + ": the unaffected decision is intact");
            switch (mode) {
                case "archive" -> check(words && Boolean.TRUE.equals(sc.archived().get(answer)),
                        "archive preserves the answer and marks it archived");
                case "revoke" -> check(words && sc.authority().get(answer) == Ledger.Authority.REVOKED,
                        "revoke withdraws the answer and keeps its history");
                case "marked-purge" -> check(!words && !sc.authority().containsKey(answer)
                        && c.entries().stream().anyMatch(Entry::marker), "a marked purge keeps only a content-free marker");
                default -> check(!words && c.entries().stream().noneMatch(Entry::marker),
                        "a marker-free erasure leaves no marker and no trace of the text in managed files");
            }
        }
        check(results.values().stream().distinct().count() == 4, "the four outcomes are observably different");

        out.println();
        out.println();
        check(allBytes(sourceDir).equals(sourceBefore), "the author's source files are byte-identical after every step");
        out.println((failed == 0 ? "PASSED " : "FAILED ") + (checks - failed) + "/" + checks + " observations");
        return failed == 0 ? 0 : 3;
    }

    /** F4: an answer about which event "it" names must not claim a witness or a lie. */
    private static boolean claimsWitnessOrLie(AuthorInterview.Alternative a) {
        String w = (a.label() + " " + a.consequence()).toLowerCase(java.util.Locale.ROOT);
        return w.contains("witness") || w.contains(" lie") || w.contains("lying");
    }

    private Map<String, byte[]> firstReading(SourceSnapshot s, String through) {
        Map<String, byte[]> m = new TreeMap<>();
        FirstReadingRun.Result r = FirstReadingRun.run(Workspace.of(s), Scope.firstReading(s.manifest(), through),
                ProviderPlan.core(), List.of(new RulesAnalyzerProvider()), 1, new ScopedCache()).value();
        for (String c : FirstReadingRun.CHANNELS) {
            m.put(c, r.channels().get(c));
        }
        return m;
    }

    private static boolean record(JournalStore store, Ledger.Notice n) throws IOException {
        Outcome<Commit> c = store.append(new AppendRequest("notice:" + n.key().prefix(32), store.head(), Ledger.NOTICE,
                n.body()), Cancellation.NONE);
        return !c.value().replayed();
    }

    private static void append(JournalStore s, String kind, Map<String, Object> body) throws IOException {
        String refusal = Ledger.admit(s.entries(), kind, body);
        if (refusal != null) {
            throw new IllegalStateException(refusal);
        }
        s.append(new AppendRequest(kind + ":" + body.get("target"), s.head(), kind, body), Cancellation.NONE).value();
    }

    /** The pair of the first identity question, or the first two characters. */
    private static String[] identityPair(Interview.State s) {
        for (Question q : Interview.questions(s, 0)) {
            if (q.kind() == Question.Kind.IDENTITY) {
                Map<String, String> pl = q.explanations().getFirst().payload();
                return new String[] {pl.get("a"), pl.get("b")};
            }
        }
        List<CastEntity> es = new ArrayList<>(s.analysis().cast().entities());
        es.sort(Comparator.comparing(CastEntity::id));
        return new String[] {es.get(0).id(), es.get(1).id()};
    }

    private static String label(Interview.State s, String id) {
        return s.analysis().cast().entity(id).map(CastEntity::label).orElse(id);
    }

    /** No aliases in the demonstration. */
    private static final class UnaryIdentity implements java.util.function.UnaryOperator<String> {
        @Override
        public String apply(String s) {
            return s;
        }
    }
}
