package org.dynamisengine.literarynlp.journal;

import java.util.Map;
import java.util.Objects;

/**
 * One committed journal entry.
 *
 * @param entryId  stable entry identifier (survives compaction of other entries)
 * @param sequence sequence within the generation
 * @param kind     entry kind, e.g. {@code decision}, {@code notice}, {@code assessment.sealed}
 * @param body     canonical body; empty for a purge marker
 * @param marker   true for a content-free purge marker
 * @param record   hex hash of the framed record
 */
public record Entry(String entryId, long sequence, String kind, Map<String, Object> body, boolean marker, String record) {
    /** Presence. */
    public Entry {
        Objects.requireNonNull(entryId, "entryId");
        Objects.requireNonNull(kind, "kind");
        body = java.util.Collections.unmodifiableMap(new java.util.TreeMap<>(Map.copyOf(body))); // members in key order (F2)
        Objects.requireNonNull(record, "record");
    }
}
