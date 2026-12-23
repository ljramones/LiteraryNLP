package org.dynamisengine.literarynlp.scope;

import java.util.LinkedHashMap;
import java.util.Map;
import org.dynamisengine.literarynlp.contract.DigestDomain;
import org.dynamisengine.literarynlp.contract.TypedDigest;
import org.dynamisengine.literarynlp.span.ByteSpan;

/**
 * K4 scope-local identifiers. Each is a short domain-separated digest of visible inputs only: an
 * item's ID depends on its universe, work and logical key (never its position or a hidden item), an
 * occurrence's on its item, exact revision, byte range, layer and ordinal within the anchor, so two
 * identical inscriptions get distinct IDs. People are never keyed by spelling: referents and events
 * take the ID of an anchoring occurrence. Revision lineage is a separate, verified relation (K5).
 */
public final class LocalIds {
    private LocalIds() {
    }

    /** Item ID: {@code i} followed by 16 hex digits. */
    public static String item(String universe, String work, String key) {
        return "i" + digest("item", Map.of("universe", universe, "work", work, "key", key)).prefix(16);
    }

    /** Work ID used as the projected document identifier: {@code w} followed by 16 hex digits. */
    public static String work(String universe, String work, String edition, String branch) {
        return "w" + digest("work", Map.of("universe", universe, "work", work, "edition", edition, "branch", branch))
                .prefix(16);
    }

    /** Occurrence ID: {@code o} followed by 20 hex digits. */
    public static String occurrence(String itemLocalId, TypedDigest revision, ByteSpan span, String layer, int ordinal) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("item", itemLocalId);
        m.put("revision", revision.wire());
        m.put("start", (long) span.start());
        m.put("end", (long) span.end());
        m.put("layer", layer);
        m.put("ordinal", (long) ordinal);
        return "o" + digest("occurrence", m).prefix(20);
    }

    /** Referent ID anchored at its first occurrence in the scope: {@code r} plus the occurrence digits. */
    public static String referent(String anchorOccurrenceId) {
        return "r" + anchorOccurrenceId.substring(1);
    }

    /** Event ID anchored at its trigger occurrence: {@code e} plus the occurrence digits. */
    public static String event(String triggerOccurrenceId) {
        return "e" + triggerOccurrenceId.substring(1);
    }

    private static TypedDigest digest(String kind, Map<String, ?> fields) {
        Map<String, Object> m = new LinkedHashMap<>(fields);
        m.put("kind", kind);
        return TypedDigest.ofCanonical(DigestDomain.LOCAL_ID, m);
    }
}
