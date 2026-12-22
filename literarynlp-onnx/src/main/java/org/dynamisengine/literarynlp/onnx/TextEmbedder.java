package org.dynamisengine.literarynlp.onnx;

import java.util.List;

/**
 * Turns texts into unit-length vectors whose dot product is their cosine similarity.
 *
 * <p>{@link MiniLmEmbedder} is the learned implementation; tests and callers may supply their own.
 */
public interface TextEmbedder {
    /** Vector length. */
    int dimension();

    /**
     * Embeds texts in order.
     *
     * @param texts texts to embed
     * @return one L2-normalised vector per text, in the same order
     */
    List<float[]> embedAll(List<String> texts);

    /** Embeds one text. */
    default float[] embed(String text) {
        return embedAll(List.of(text)).getFirst();
    }

    /** Whether the text is longer than the embedder reads (its tail is ignored); false by default. */
    default boolean truncates(String text) {
        return false;
    }

    /** Short identifier of the model, recorded with every candidate it produces. */
    String modelId();
}
