package org.dynamisengine.literarynlp.burrtoken;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.function.Function;
import org.dynamisengine.literarynlp.source.Evidence;

/**
 * Fits ranked evidence into a model-token budget, whole items only, with exact counts.
 *
 * <p>Items are taken in rank order. Each is rendered (by default {@code [paragraphId[start,end)] cited text}) and
 * added only if the exact token count of the whole packet text, separators included, stays within the budget. The
 * total is re-counted on the joined text each time rather than summed, because subword merges at item boundaries can
 * make a sum wrong. The first item that does not fit is {@link EvidencePacket.Status#OVER_BUDGET} and every later
 * item is {@link EvidencePacket.Status#AFTER_CUTOFF}, so the packet is always a prefix of the ranking. A citation is
 * never shortened to make it fit. An item whose text the counter refuses (for example an unpaired surrogate) is
 * left out as {@link EvidencePacket.Status#UNCOUNTABLE} and the next item is tried. If the counter cannot count at
 * all, nothing is included and the packet says budgeting was unavailable; no estimate is substituted.
 *
 * <p>The budget covers the packet text only: room for instructions, a chat template and BOS must be reserved by the
 * caller, counted with the same tokenizer.
 */
public final class EvidencePackets {
    /** Placed between rendered items in the packet text. */
    public static final String SEPARATOR = "\n\n";

    /** The default rendering: the citation's locator in brackets, a space, and the exact cited text. */
    public static final Function<Evidence, String> DEFAULT_RENDERER =
            e -> "[" + e.citation().locator() + "] " + e.citation().text();

    private EvidencePackets() {
    }

    /**
     * Builds a packet with the {@linkplain #DEFAULT_RENDERER default rendering}.
     *
     * @param rankedEvidence evidence, best first
     * @param counter        the model-token counter
     * @param maxTokens      the token budget for the packet text, zero or more
     * @return the packet
     */
    public static EvidencePacket build(List<Evidence> rankedEvidence, ModelTokenCounter counter, int maxTokens) {
        return build(rankedEvidence, counter, maxTokens, DEFAULT_RENDERER);
    }

    /**
     * Builds a packet with a caller-supplied rendering of each item.
     *
     * @param rankedEvidence evidence, best first
     * @param counter        the model-token counter
     * @param maxTokens      the token budget for the packet text, zero or more
     * @param renderer       how an item appears in the packet text; must not return {@code null}
     * @return the packet
     */
    public static EvidencePacket build(List<Evidence> rankedEvidence, ModelTokenCounter counter, int maxTokens,
                                       Function<Evidence, String> renderer) {
        Objects.requireNonNull(rankedEvidence, "rankedEvidence");
        Objects.requireNonNull(counter, "counter");
        Objects.requireNonNull(renderer, "renderer");
        if (maxTokens < 0) {
            throw new IllegalArgumentException("negative token budget");
        }
        List<String> rendered = new ArrayList<>(rankedEvidence.size());
        for (Evidence e : rankedEvidence) {
            rendered.add(Objects.requireNonNull(renderer.apply(Objects.requireNonNull(e, "evidence")), "rendered"));
        }

        if (counter.tokenizerId().isEmpty()) {
            String reason = counter.count("") instanceof ModelTokenCounter.Unavailable u ? u.reason()
                    : "the counter has no tokenizer identity";
            return unbudgeted(rankedEvidence, rendered, maxTokens, reason);
        }
        String tokenizerId = counter.tokenizerId().get();
        ModelTokenCounter.Result empty = counter.count("");
        if (!(empty instanceof ModelTokenCounter.Count zero)) {
            return unbudgeted(rankedEvidence, rendered, maxTokens, ((ModelTokenCounter.Unavailable) empty).reason());
        }

        List<EvidencePacket.Item> items = new ArrayList<>(rankedEvidence.size());
        StringBuilder text = new StringBuilder();
        int total = zero.tokens();
        boolean cutoff = false;
        for (int rank = 0; rank < rankedEvidence.size(); rank++) {
            Evidence evidence = rankedEvidence.get(rank);
            String piece = rendered.get(rank);
            ModelTokenCounter.Result own = counter.count(piece);
            if (own instanceof ModelTokenCounter.Unavailable u) {
                items.add(new EvidencePacket.Item(rank, evidence, piece, OptionalInt.empty(), OptionalInt.empty(),
                        EvidencePacket.Status.UNCOUNTABLE, u.reason()));
                continue;
            }
            ModelTokenCounter.Count ownCount = checked((ModelTokenCounter.Count) own, tokenizerId);
            if (cutoff) {
                items.add(new EvidencePacket.Item(rank, evidence, piece, OptionalInt.of(ownCount.tokens()),
                        OptionalInt.empty(), EvidencePacket.Status.AFTER_CUTOFF, "ranked below an item that did not fit"));
                continue;
            }
            String candidate = text.isEmpty() ? piece : text + SEPARATOR + piece;
            ModelTokenCounter.Result joined = counter.count(candidate);
            if (joined instanceof ModelTokenCounter.Unavailable u) {
                items.add(new EvidencePacket.Item(rank, evidence, piece, OptionalInt.of(ownCount.tokens()),
                        OptionalInt.empty(), EvidencePacket.Status.UNCOUNTABLE, u.reason()));
                continue;
            }
            int after = checked((ModelTokenCounter.Count) joined, tokenizerId).tokens();
            if (after <= maxTokens) {
                items.add(new EvidencePacket.Item(rank, evidence, piece, OptionalInt.of(ownCount.tokens()),
                        OptionalInt.of(after - total), EvidencePacket.Status.INCLUDED, ""));
                text.setLength(0);
                text.append(candidate);
                total = after;
            } else {
                items.add(new EvidencePacket.Item(rank, evidence, piece, OptionalInt.of(ownCount.tokens()),
                        OptionalInt.of(after - total), EvidencePacket.Status.OVER_BUDGET,
                        "would make the packet " + after + " tokens, over the budget of " + maxTokens));
                cutoff = true;
            }
        }
        return new EvidencePacket(maxTokens, new EvidencePacket.Budgeted(tokenizerId, total), items, text.toString());
    }

    private static EvidencePacket unbudgeted(List<Evidence> evidence, List<String> rendered, int maxTokens,
                                             String reason) {
        List<EvidencePacket.Item> items = new ArrayList<>(evidence.size());
        for (int rank = 0; rank < evidence.size(); rank++) {
            items.add(new EvidencePacket.Item(rank, evidence.get(rank), rendered.get(rank), OptionalInt.empty(),
                    OptionalInt.empty(), EvidencePacket.Status.NOT_BUDGETED, "token budgeting unavailable"));
        }
        return new EvidencePacket(maxTokens, new EvidencePacket.Unbudgeted("token budgeting unavailable: " + reason),
                items, "");
    }

    /** Every count in one packet must come from one tokenizer. */
    private static ModelTokenCounter.Count checked(ModelTokenCounter.Count count, String tokenizerId) {
        if (!count.tokenizerId().equals(tokenizerId)) {
            throw new IllegalStateException("counter changed tokenizer mid-packet: " + count.tokenizerId());
        }
        return count;
    }
}
