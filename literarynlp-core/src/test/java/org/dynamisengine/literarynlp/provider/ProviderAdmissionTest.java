package org.dynamisengine.literarynlp.provider;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.dynamisengine.literarynlp.contract.Outcome;
import org.dynamisengine.literarynlp.contract.Status;
import org.dynamisengine.literarynlp.run.FirstReadingRun;
import org.dynamisengine.literarynlp.run.ScopedCache;
import org.dynamisengine.literarynlp.run.Workspace;
import org.dynamisengine.literarynlp.scope.Projection;
import org.dynamisengine.literarynlp.scope.Scope;
import org.dynamisengine.literarynlp.scope.ScopeFixtures;
import org.dynamisengine.literarynlp.scope.SourceSnapshot;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** K7, API-03, EPI-03, OPUS-03, C-02, C-08, RET-02 (Q03, Q11 provider rows within LIT-002). */
class ProviderAdmissionTest {

    static final List<Provider> CORE = List.of(new RulesAnalyzerProvider());

    @Test
    void discoveryListsAnExtraJarButNeverSelectsItAndResultsAreUnchanged() {
        List<ProviderDescriptor> found = ProviderCatalog.discover(getClass().getClassLoader());
        assertTrue(found.stream().anyMatch(d -> d.id().equals("example.extra.annotator")), "discovery lists");
        SourceSnapshot s = ScopeFixtures.draft();
        Scope scope = Scope.firstReading(s.manifest(), "draft/part-1/s3");
        var plain = FirstReadingRun.run(Workspace.of(s), scope, ProviderPlan.core(), CORE, 1, new ScopedCache()).value();
        List<Provider> withExtra = List.of(new ExtraJarProvider(), new RulesAnalyzerProvider());
        var extra = FirstReadingRun.run(Workspace.of(s), scope, ProviderPlan.core(), withExtra, 1, new ScopedCache()).value();
        for (String c : FirstReadingRun.CHANNELS) {
            assertArrayEquals(plain.channels().get(c), extra.channels().get(c), c);
        }
    }

    @Test
    void plansSelectExactlyAndFallBackOnlyWhenListed() {
        ProviderPlan missing = ProviderPlan.core().with(ProviderDescriptor.Capability.LINGUISTIC_ANNOTATION,
                new ProviderPlan.Selection("example.extra.annotator", "1.0.0", List.of()));
        assertEquals(Status.PROVIDER_UNAVAILABLE, refusal(missing.resolve(List.of(new ExtraJarProvider()))),
                "no automatic fallback to another version");
        ProviderPlan fallback = ProviderPlan.core().with(ProviderDescriptor.Capability.LINGUISTIC_ANNOTATION,
                new ProviderPlan.Selection("example.extra.annotator", "1.0.0",
                        List.of(ProviderPlan.RULES_ANALYZER + "@" + RulesAnalyzerProvider.VERSION)));
        assertEquals(RulesAnalyzerProvider.class, fallback.resolve(List.of(new ExtraJarProvider(), new RulesAnalyzerProvider()))
                .value().get(ProviderDescriptor.Capability.LINGUISTIC_ANNOTATION).getClass());
        assertNotEquals(ProviderPlan.core().digest(), fallback.digest(), "fallbacks are part of the plan identity");
        assertEquals(Status.PROVIDER_UNAVAILABLE, refusal(ProviderPlan.core().resolve(List.of())));
    }

    @Test
    void remoteProvidersAndInterpretationAreRefusedInTheCore() {
        Provider remote = () -> new ProviderDescriptor("example.hosted.reader", "1", ProviderDescriptor.Capability.INTERPRETATION,
                ProviderDescriptor.Locality.REMOTE, ProviderDescriptor.Delay.BATCH,
                ProviderDescriptor.Authorization.SEPARATE_AUTHORIZATION, ProviderDescriptor.Determinism.NONDETERMINISTIC,
                Set.of("en"), new ProviderDescriptor.Limits(0, 0, 0), ProviderDescriptor.InputOrigin.SERIALIZED_REQUEST, "");
        Provider local = () -> new ProviderDescriptor("example.local.reader", "1", ProviderDescriptor.Capability.INTERPRETATION,
                ProviderDescriptor.Locality.LOCAL_PROCESS, ProviderDescriptor.Delay.BATCH,
                ProviderDescriptor.Authorization.OPT_IN, ProviderDescriptor.Determinism.SEEDED,
                Set.of("en"), new ProviderDescriptor.Limits(0, 0, 0), ProviderDescriptor.InputOrigin.SERIALIZED_REQUEST, "");
        ProviderPlan wantsRemote = ProviderPlan.core().with(ProviderDescriptor.Capability.INTERPRETATION,
                new ProviderPlan.Selection("example.hosted.reader", "1", List.of()));
        assertEquals(Status.UNSUPPORTED, refusal(wantsRemote.resolve(List.of(new RulesAnalyzerProvider(), remote))));
        ProviderPlan wantsLocal = ProviderPlan.core().with(ProviderDescriptor.Capability.INTERPRETATION,
                new ProviderPlan.Selection("example.local.reader", "1", List.of()));
        assertEquals(Status.UNSUPPORTED, refusal(wantsLocal.resolve(List.of(new RulesAnalyzerProvider(), local))),
                "interpretation needs an explicit opt-in the core never gives");
    }

    @Test
    void aWholeBookImportIsRefusedAtAPrefixBeforeAnyOutputIsRead(@TempDir Path dir) throws IOException {
        SourceSnapshot s = ScopeFixtures.draft();
        Projection whole = Projection.project(s, Scope.retrospective(s.manifest())).value();
        Projection prefix = Projection.project(s, Scope.firstReading(s.manifest(), "draft/part-1/s3")).value();
        ProviderPlan plan = ProviderPlan.core().trusting("booknlp@1.0.7");
        ImportProvenance wholeBook = ImportAdmission.provenanceFor(whole, "booknlp@1.0.7");
        assertEquals(Status.OUT_OF_SCOPE, refusal(ImportAdmission.admit(prefix, plan, wholeBook)));
        assertTrue(ImportAdmission.admit(whole, plan, wholeBook).isComplete(), "retrospective use stays available");
        ImportProvenance forged = new ImportProvenance("booknlp@1.0.7", prefix.digest(), wholeBook.input());
        assertEquals(Status.OUT_OF_SCOPE, refusal(ImportAdmission.admit(prefix, plan, forged)),
                "naming the prefix is not enough: the input bytes must be the prefix export");
        assertEquals(Status.PROVIDER_UNAVAILABLE, refusal(ImportAdmission.admit(prefix, ProviderPlan.core(),
                ImportAdmission.provenanceFor(prefix, "booknlp@1.0.7"))), "untrusted generator");
        assertEquals(Status.INVALID_INPUT, refusal(ImportAdmission.admit(prefix, plan, null)), "unknown provenance");
        Path input = dir.resolve("in.txt");
        Files.write(input, ImportAdmission.exportBytes(whole));
        Path out = dir.resolve("no-output-here");
        var r = ImportAdmission.readBookNlp(prefix, plan, wholeBook, input, out, "x");
        assertEquals(Status.OUT_OF_SCOPE, refusal(r), "refused before the (absent) output directory is touched");
        assertEquals(Status.CONFLICT, refusal(ImportAdmission.readBookNlp(prefix, plan,
                ImportAdmission.provenanceFor(prefix, "booknlp@1.0.7"), input, out, "x")),
                "correct provenance, but the input file holds the whole book");
    }

    @Test
    void theAdmittedPrefixIsIdenticalUnderAChangedEnding() {
        SourceSnapshot s = ScopeFixtures.draft();
        SourceSnapshot changed = ScopeFixtures.draft(ScopeFixtures.S1, ScopeFixtures.S3, ScopeFixtures.NOTE,
                ScopeFixtures.WITHHELD, "A different ending entirely.", ScopeFixtures.CANARY_TITLE);
        Projection a = Projection.project(s, Scope.firstReading(s.manifest(), "draft/part-1/s3")).value();
        Projection b = Projection.project(changed, Scope.firstReading(changed.manifest(), "draft/part-1/s3")).value();
        assertEquals(a.digest(), b.digest());
        assertArrayEquals(ImportAdmission.exportBytes(a), ImportAdmission.exportBytes(b));
        assertEquals(ImportAdmission.expectedInput(a), ImportAdmission.expectedInput(b));
    }

    @Test
    void prefixProjectionsEqualDirectProjectionsAtEveryBoundary() {
        SourceSnapshot s = ScopeFixtures.draft();
        Projection whole = Projection.project(s, Scope.retrospective(s.manifest())).value();
        List<String> keys = List.of("draft/part-1/s1", "draft/part-1/s3", "draft/part-2/s5");
        for (int k = 1; k <= 3; k++) {
            Projection direct = Projection.project(s, Scope.retrospective(s.manifest()).through(keys.get(k - 1))).value();
            assertEquals(direct.digest(), whole.prefix(k).digest(), "boundary " + k);
        }
    }

    @Test
    void windowsAreRecomputedAtTheBoundary() {
        SourceSnapshot s = ScopeFixtures.draft();
        Projection whole = Projection.project(s, Scope.retrospective(s.manifest())).value();
        Projection prefix = whole.prefix(2);
        List<List<String>> w = LocalWindows.of(prefix, 1, 1);
        assertEquals(List.of(whole.itemIds().get(0), whole.itemIds().get(1)), w.get(1), "clipped at the boundary");
        assertNotEquals(LocalWindows.of(whole, 1, 1).get(1), w.get(1), "a longer run's window would have leaked");
        for (List<String> win : w) {
            assertTrue(prefix.itemIds().containsAll(win));
        }
    }

    @Test
    void onlineStateReproducesTruncatedExecutionAndRefusesForeignCheckpoints() {
        OnlineAnalysis<Long> bytes = new OnlineAnalysis<>() {
            @Override
            public Long initial() {
                return 0L;
            }

            @Override
            public Long step(Long st, Projection.Item item) {
                return st * 31 + item.text().byteLength();
            }
        };
        SourceSnapshot s = ScopeFixtures.draft();
        Projection whole = Projection.project(s, Scope.retrospective(s.manifest())).value();
        var full = bytes.run(whole);
        for (int k = 1; k <= whole.items().size(); k++) {
            assertEquals(bytes.run(whole.prefix(k)).getLast().state(), full.get(k - 1).state(), "checkpoint " + k);
        }
        assertEquals(full.getLast().state(), bytes.resume(full.get(0), whole).value());
        SourceSnapshot edited = s.withItemText("draft/part-1/s1", ScopeFixtures.utf8("Changed opening."));
        Projection other = Projection.project(edited, Scope.retrospective(edited.manifest())).value();
        assertEquals(Status.STALE, refusal(bytes.resume(full.get(0), other)));
    }

    @Test
    void exactBudgetsNeedACompatibleCounterAndNeverEstimate() {
        TokenCounter chars = new TokenCounter() {
            @Override
            public ProviderDescriptor descriptor() {
                return new ProviderDescriptor("test.char.counter", "1", ProviderDescriptor.Capability.TOKEN_COUNTING,
                        ProviderDescriptor.Locality.IN_PROCESS, ProviderDescriptor.Delay.INTERACTIVE,
                        ProviderDescriptor.Authorization.OPT_IN, ProviderDescriptor.Determinism.DETERMINISTIC, Set.of("en"),
                        new ProviderDescriptor.Limits(0, 0, 0), ProviderDescriptor.InputOrigin.SERIALIZED_REQUEST, "");
            }

            @Override
            public String tokenizer() {
                return "test-codepoints";
            }

            @Override
            public Outcome<Long> count(String req) {
                return Outcome.complete((long) req.codePointCount(0, req.length()));
            }
        };
        String request = "<s>[INST] Read: \u201CRene\u0301e\u201D [/INST]";
        assertEquals(Status.PROVIDER_UNAVAILABLE, refusal(ExactBudget.check(ProviderPlan.core(), CORE, "test-codepoints",
                request, 10, 1000)), "no counter: refused, not estimated");
        ProviderPlan plan = ProviderPlan.core().with(ProviderDescriptor.Capability.TOKEN_COUNTING,
                new ProviderPlan.Selection("test.char.counter", "1", List.of()));
        List<Provider> ps = List.of(new RulesAnalyzerProvider(), chars);
        assertEquals((long) request.codePointCount(0, request.length()),
                ExactBudget.check(plan, ps, "test-codepoints", request, 10, 1000).value());
        assertEquals(Status.UNSUPPORTED, refusal(ExactBudget.check(plan, ps, "llama-3.2", request, 10, 1000)));
        assertEquals(Status.BUDGET_EXCEEDED, refusal(ExactBudget.check(plan, ps, "test-codepoints", request, 10, 40)),
                "reserved output counts");
    }

    @Test
    void theInputBudgetRefusesBeforeAnalysis() {
        SourceSnapshot s = ScopeFixtures.draft();
        var r = FirstReadingRun.run(Workspace.of(s), Scope.firstReading(s.manifest(), "draft/part-1/s3"),
                ProviderPlan.core().withBudget(20), CORE, 1, new ScopedCache());
        assertEquals(Status.BUDGET_EXCEEDED, refusal(r));
        assertFalse(r.isComplete());
    }

    static Status refusal(Outcome<?> o) {
        return ((Outcome.Refused<?>) o).status();
    }
}
