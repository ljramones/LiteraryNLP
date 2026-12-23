package org.dynamisengine.literarynlp.run;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.dynamisengine.literarynlp.bench.Lit002Benchmark;
import org.dynamisengine.literarynlp.bench.SyntheticNovel;
import org.dynamisengine.literarynlp.contract.Outcome;
import org.dynamisengine.literarynlp.provider.ProviderPlan;
import org.dynamisengine.literarynlp.provider.RulesAnalyzerProvider;
import org.dynamisengine.literarynlp.scope.Scope;
import org.dynamisengine.literarynlp.scope.SourceSnapshot;
import org.junit.jupiter.api.Test;

/**
 * Regression found by the step 6 benchmark: a first reading of a 100k-word novel wrote channels larger
 * than the 16 MiB parse limit and failed. Library output now uses {@code CanonicalJson.Limits.OUTPUT}.
 */
class FirstReadingRunScaleTest {
    @Test
    void aWholeNovelCompletes() {
        SourceSnapshot s = Lit002Benchmark.snapshot(Lit002Benchmark.texts(SyntheticNovel.generate(42, 100_000, 20)));
        Outcome<FirstReadingRun.Result> r = FirstReadingRun.run(Workspace.of(s),
                Scope.firstReading(s.manifest(), s.manifest().items().getLast().key()), ProviderPlan.core(),
                List.of(new RulesAnalyzerProvider()), Math.min(8, Runtime.getRuntime().availableProcessors()), new ScopedCache());
        assertTrue(r instanceof Outcome.Complete, () -> "refused: " + r);
        assertEquals(20, r.value().journals().size());
        assertTrue(r.value().channels().get("journal").length > 16 * 1024 * 1024, "the case that used to fail");
    }
}
