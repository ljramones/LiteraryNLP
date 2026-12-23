package org.dynamisengine.literarynlp.revision;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import org.dynamisengine.literarynlp.contract.TypedDigest;
import org.dynamisengine.literarynlp.span.ByteSpan;

/**
 * An applicable premise of a decision: an exact anchor, the claim it supports, and whether the claim
 * depends on the anchor's position (a relocation then requires recomputation).
 *
 * @param anchor           exact anchor
 * @param claim            what the premise supports, in the author's or generator's words
 * @param positionSensitive true when moving the anchor can change the conclusion
 */
public record Premise(Alignment.Anchor anchor, String claim, boolean positionSensitive) {
    /** Presence. */
    public Premise {
        Objects.requireNonNull(anchor, "anchor");
        claim = claim == null ? "" : claim;
    }

    /** Canonical form. */
    public Map<String, Object> toCanonical() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("anchor", anchor.toCanonical());
        m.put("claim", claim);
        m.put("positionSensitive", positionSensitive);
        return m;
    }

    /** Reads the canonical form. */
    @SuppressWarnings("unchecked")
    public static Premise fromCanonical(Map<String, Object> m) {
        Map<String, Object> a = (Map<String, Object>) m.get("anchor");
        Alignment.Anchor anchor = new Alignment.Anchor((String) a.get("item"), TypedDigest.parse((String) a.get("revision")),
                new ByteSpan(((Long) a.get("start")).intValue(), ((Long) a.get("endExclusive")).intValue()), (String) a.get("quote"),
                (String) a.get("before"), (String) a.get("after"));
        return new Premise(anchor, (String) m.get("claim"), Boolean.TRUE.equals(m.get("positionSensitive")));
    }
}
