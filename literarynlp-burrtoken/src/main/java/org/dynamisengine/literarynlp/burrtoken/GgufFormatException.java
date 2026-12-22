package org.dynamisengine.literarynlp.burrtoken;

import java.io.IOException;

/** A file is not a GGUF file this reader understands, or its tokenizer metadata is malformed. */
public final class GgufFormatException extends IOException {
    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception.
     *
     * @param message what is wrong, with the byte position where it helps
     */
    public GgufFormatException(String message) {
        super(message);
    }
}
