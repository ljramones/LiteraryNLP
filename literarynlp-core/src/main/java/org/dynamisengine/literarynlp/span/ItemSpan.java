package org.dynamisengine.literarynlp.span;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import org.dynamisengine.literarynlp.contract.Outcome;
import org.dynamisengine.literarynlp.contract.Status;
import org.dynamisengine.literarynlp.contract.TypedDigest;

/**
 * K3 canonical span: a half-open byte range on one exact item revision. UTF-16 and code-point forms
 * are derived from it, never stored as authority.
 *
 * @param item     item key (a projection-local key when it leaves the author's store)
 * @param revision the item revision it was computed on
 * @param span     the byte range
 */
public record ItemSpan(String item, TypedDigest revision, ByteSpan span) {

    /** Validates presence. */
    public ItemSpan {
        Objects.requireNonNull(item, "item");
        Objects.requireNonNull(revision, "revision");
        Objects.requireNonNull(span, "span");
    }

    /**
     * Checks the span against an item: the key, then the revision (a different revision is
     * {@link Status#STALE}), then bounds and boundaries; returns the exact verified text.
     */
    public Outcome<String> verify(TextItem source, boolean display) {
        if (!source.key().equals(item)) {
            return Outcome.refused(Status.INVALID_INPUT, "span names another item");
        }
        if (!source.revision().equals(revision)) {
            return Outcome.refused(Status.STALE, "span was computed on another revision of the item");
        }
        return source.slice(span, display);
    }

    /** Canonical JSON form with explicit units and bounds. */
    public Map<String, Object> toCanonical() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("item", item);
        m.put("revision", revision.wire());
        m.put("unit", "utf8-byte");
        m.put("start", (long) span.start());
        m.put("endExclusive", (long) span.end());
        return m;
    }
}
