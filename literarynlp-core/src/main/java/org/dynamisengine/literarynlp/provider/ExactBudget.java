package org.dynamisengine.literarynlp.provider;

import java.util.List;
import org.dynamisengine.literarynlp.contract.Outcome;
import org.dynamisengine.literarynlp.contract.Status;

/**
 * RET-02 exact token budgeting. The budget is checked on the complete serialized request (template,
 * separators and content concatenated) plus reserved output, using a counter the plan names and whose
 * tokenizer matches the target. Without one the operation is refused; words are never used as an
 * estimate.
 */
public final class ExactBudget {
    private ExactBudget() {
    }

    /**
     * Checks a request against a token limit.
     *
     * @param plan              the plan (must select a TOKEN_COUNTING provider)
     * @param available         providers supplied by the caller
     * @param targetTokenizer   the tokenizer of the target model
     * @param serializedRequest the complete request exactly as it will be sent
     * @param reservedOutput    tokens reserved for output
     * @param limit             context limit in tokens
     * @return the exact input count when it fits
     */
    public static Outcome<Long> check(ProviderPlan plan, List<? extends Provider> available, String targetTokenizer,
                                      String serializedRequest, long reservedOutput, long limit) {
        if (!plan.selections().containsKey(ProviderDescriptor.Capability.TOKEN_COUNTING)) {
            return Outcome.refused(Status.PROVIDER_UNAVAILABLE, "exact budgeting needs a token counter in the plan");
        }
        Outcome<java.util.Map<ProviderDescriptor.Capability, Provider>> resolved = plan.resolve(available);
        if (resolved instanceof Outcome.Refused<java.util.Map<ProviderDescriptor.Capability, Provider>> r) {
            return r.as();
        }
        Provider p = resolved.value().get(ProviderDescriptor.Capability.TOKEN_COUNTING);
        if (!(p instanceof TokenCounter counter)) {
            return Outcome.refused(Status.UNSUPPORTED, "the selected provider does not count tokens");
        }
        if (!counter.tokenizer().equals(targetTokenizer)) {
            return Outcome.refused(Status.UNSUPPORTED, "counter reproduces " + counter.tokenizer() + ", target uses "
                    + targetTokenizer);
        }
        Outcome<Long> n = counter.count(serializedRequest);
        if (n instanceof Outcome.Refused<Long> r) {
            return r;
        }
        if (n.value() + reservedOutput > limit) {
            return Outcome.refused(Status.BUDGET_EXCEEDED, "request needs " + n.value() + " + " + reservedOutput
                    + " reserved tokens; limit " + limit);
        }
        return n;
    }
}
