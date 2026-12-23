package org.dynamisengine.literarynlp.journal;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Acknowledgment of a committed entry. A retry of the same request returns an identical receipt for
 * as long as the entry's location is unchanged; after a compaction of other entries the receipt names
 * the entry's current location under the same stable entry ID.
 *
 * @param entryId    stable entry ID
 * @param generation generation holding the entry
 * @param sequence   its sequence
 * @param record     hex hash of its framed record
 * @param purged     true when the entry was purged (only a marker remains)
 */
public record Receipt(String entryId, long generation, long sequence, String record, boolean purged) {
    /** Canonical form. */
    public Map<String, Object> toCanonical() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("entryId", entryId);
        m.put("generation", generation);
        m.put("sequence", sequence);
        m.put("record", record);
        if (purged) {
            m.put("purged", true);
        }
        return m;
    }
}
