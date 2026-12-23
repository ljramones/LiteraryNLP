package org.dynamisengine.literarynlp.provider;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.dynamisengine.literarynlp.contract.DigestDomain;
import org.dynamisengine.literarynlp.contract.Outcome;
import org.dynamisengine.literarynlp.contract.Status;
import org.dynamisengine.literarynlp.contract.TypedDigest;
import org.dynamisengine.literarynlp.scope.Projection;

/**
 * Online (streaming) analysis with verified checkpoints. The state after item {@code k} must equal the
 * state of a run truncated at {@code k}; a checkpoint records the digest of the prefix it summarises,
 * so resuming from it on a projection whose prefix differs is refused as {@code STALE}.
 *
 * @param <S> immutable state
 */
public interface OnlineAnalysis<S> {
    /** Initial state. */
    S initial();

    /** Next state after one visible item. */
    S step(S state, Projection.Item item);

    /**
     * A checkpoint.
     *
     * @param state  state after {@code items} items
     * @param items  number of items consumed
     * @param prefix digest of the consumed items' identities and revisions
     * @param <S>    state type
     */
    record Checkpoint<S>(S state, int items, TypedDigest prefix) {
    }

    /** Runs over every visible item, returning a checkpoint after each. */
    default List<Checkpoint<S>> run(Projection projection) {
        List<Checkpoint<S>> out = new ArrayList<>();
        S s = initial();
        for (int k = 0; k < projection.items().size(); k++) {
            s = step(s, projection.items().get(k));
            out.add(new Checkpoint<>(s, k + 1, prefixDigest(projection, k + 1)));
        }
        return out;
    }

    /** Continues from a checkpoint to the end of a projection, refusing a checkpoint for another prefix. */
    default Outcome<S> resume(Checkpoint<S> from, Projection projection) {
        if (from.items() > projection.items().size() || !prefixDigest(projection, from.items()).equals(from.prefix())) {
            return Outcome.refused(Status.STALE, "checkpoint summarises a different prefix");
        }
        S s = from.state();
        for (int k = from.items(); k < projection.items().size(); k++) {
            s = step(s, projection.items().get(k));
        }
        return Outcome.complete(s);
    }

    /** Digest of the first {@code k} items' identities and revisions. */
    static TypedDigest prefixDigest(Projection projection, int k) {
        List<Object> items = new ArrayList<>();
        for (Projection.Item i : projection.items().subList(0, k)) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("item", i.id());
            m.put("revision", i.text().revision().wire());
            items.add(m);
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("kind", "online-prefix");
        m.put("items", items);
        return TypedDigest.ofCanonical(DigestDomain.LOCAL_ID, m);
    }
}
