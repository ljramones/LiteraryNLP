package org.dynamisengine.literarynlp.journal;

/**
 * Result of an append.
 *
 * @param receipt  the receipt
 * @param replayed true when this was a retry of an already committed request (nothing was written)
 */
public record Commit(Receipt receipt, boolean replayed) {
}
