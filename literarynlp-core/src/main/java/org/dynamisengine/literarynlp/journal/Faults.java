package org.dynamisengine.literarynlp.journal;

import java.io.IOException;

/**
 * Package-private fault injection for crash and disk-error tests. Production stores use {@link #NONE}.
 */
interface Faults {
    /** No faults. */
    Faults NONE = new Faults() {
    };

    /** Write boundaries at which a fault can strike. */
    enum Point {
        /** Before any byte of the record is written. */
        BEFORE_RECORD,
        /** After the record bytes are written and forced, before the head is replaced. */
        AFTER_RECORD,
        /** After the new head is written to its temporary file, before the atomic rename. */
        AFTER_HEAD_TEMP,
        /** After the head rename, before acknowledgment. */
        BEFORE_ACK
    }

    /** Number of record bytes to actually write before simulating a torn write, or -1 for all. */
    default int tornWriteAfter(long sequence, int frameLength) {
        return -1;
    }

    /** Called at a boundary; may throw to simulate a crash or disk error. */
    default void at(Point point, long sequence) throws IOException {
    }

    /** Called instead of {@code force}; may throw to simulate a disk error. */
    default void beforeForce(long sequence) throws IOException {
    }
}
