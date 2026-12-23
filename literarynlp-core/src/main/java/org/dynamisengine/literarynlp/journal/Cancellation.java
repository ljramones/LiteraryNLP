package org.dynamisengine.literarynlp.journal;

/** Cooperative cancellation, honoured before the write boundary only. */
@FunctionalInterface
public interface Cancellation {
    /** Never cancelled. */
    Cancellation NONE = () -> false;

    /** True when the caller has cancelled. */
    boolean cancelled();
}
