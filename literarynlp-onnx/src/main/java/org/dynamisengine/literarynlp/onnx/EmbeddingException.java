package org.dynamisengine.literarynlp.onnx;

/** ONNX Runtime failed to load a model or to run it. */
public final class EmbeddingException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception.
     *
     * @param message what failed
     * @param cause   the runtime's own exception
     */
    public EmbeddingException(String message, Throwable cause) {
        super(message, cause);
    }
}
