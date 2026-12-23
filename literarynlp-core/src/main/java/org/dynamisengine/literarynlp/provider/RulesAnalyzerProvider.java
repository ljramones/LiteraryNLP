package org.dynamisengine.literarynlp.provider;

import java.util.Set;
import org.dynamisengine.literarynlp.analysis.Analysis;
import org.dynamisengine.literarynlp.analysis.Analyzer;
import org.dynamisengine.literarynlp.contract.Outcome;
import org.dynamisengine.literarynlp.contract.Status;
import org.dynamisengine.literarynlp.scope.Projection;

/**
 * The built-in deterministic rules analyzer as an explicitly planned provider. It receives a
 * physically scoped projection and runs the full analysis on it (a global analysis recomputed on the
 * declared prefix), within the plan's input budget.
 */
public final class RulesAnalyzerProvider implements Provider {
    /** Version recorded in plans and run manifests. */
    public static final String VERSION = "0.2.0";
    private static final ProviderDescriptor DESCRIPTOR = new ProviderDescriptor(ProviderPlan.RULES_ANALYZER, VERSION,
            ProviderDescriptor.Capability.LINGUISTIC_ANNOTATION, ProviderDescriptor.Locality.IN_PROCESS,
            ProviderDescriptor.Delay.INTERACTIVE, ProviderDescriptor.Authorization.CORE,
            ProviderDescriptor.Determinism.DETERMINISTIC, Set.of("en"),
            new ProviderDescriptor.Limits(0, 1, 0), ProviderDescriptor.InputOrigin.SCOPED_PROJECTION,
            "counts and stage names only; no prose");

    @Override
    public ProviderDescriptor descriptor() {
        return DESCRIPTOR;
    }

    /** Analyses the projection, refusing input beyond the budget before doing any work. */
    public Outcome<Analysis> analyze(Projection projection, long maxInputBytes) {
        long bytes = projection.items().stream().mapToLong(i -> i.text().byteLength()).sum();
        if (maxInputBytes > 0 && bytes > maxInputBytes) {
            return Outcome.refused(Status.BUDGET_EXCEEDED, "projected input exceeds the plan's budget");
        }
        if (projection.items().isEmpty()) {
            return Outcome.refused(Status.NO_MATCH, "no visible prose in the scope");
        }
        return Outcome.complete(Analyzer.analyze(projection.toBook()));
    }
}
