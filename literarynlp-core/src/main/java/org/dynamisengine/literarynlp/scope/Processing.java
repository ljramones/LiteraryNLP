package org.dynamisengine.literarynlp.scope;

/** SRC-01 processing state of an item, recorded independently of composition and authorization. */
public enum Processing {
    /** Not yet processed. */
    PENDING,
    /** Read successfully. */
    READ,
    /** Processing failed. A failed mandatory input blocks complete coverage. */
    FAILED,
    /** Deliberately not processed. A skipped mandatory input blocks complete coverage. */
    SKIPPED
}
