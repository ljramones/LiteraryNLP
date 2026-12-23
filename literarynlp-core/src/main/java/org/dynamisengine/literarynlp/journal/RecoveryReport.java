package org.dynamisengine.literarynlp.journal;

import java.util.List;

/**
 * What opening a store found and did. Nothing is ever discarded silently: every repair is listed.
 *
 * @param committed         committed entries readable after recovery
 * @param rolledForward     complete, chain-valid records found after the head and committed by recovery
 * @param quarantinedBytes  bytes of an unacknowledged incomplete or damaged tail moved to quarantine
 * @param readOnly          true when the store refuses writes
 * @param readOnlyReason    why, or empty
 * @param actions           human-readable list of findings and actions, free of entry content
 */
public record RecoveryReport(long committed, long rolledForward, long quarantinedBytes, boolean readOnly,
                             String readOnlyReason, List<String> actions) {
    /** Copies. */
    public RecoveryReport {
        actions = List.copyOf(actions);
        readOnlyReason = readOnlyReason == null ? "" : readOnlyReason;
    }
}
