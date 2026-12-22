package org.dynamisengine.literarynlp.burrtoken;

import java.util.Objects;

/** The adapter will not count with a tokenizer file: its family needs a native tokenizer, or BurrToken refused it. */
public final class TokenizerRefusedException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    /** {@code model/pre} of the refused file. */
    private final String family;
    /** Why it was refused. */
    private final String reason;

    /**
     * Creates the exception.
     *
     * @param family {@code model/pre} of the refused file
     * @param reason why it was refused
     */
    public TokenizerRefusedException(String family, String reason) {
        super("native tokenizer required for " + family + ": " + reason);
        this.family = Objects.requireNonNull(family, "family");
        this.reason = Objects.requireNonNull(reason, "reason");
    }

    /** {@code model/pre} of the refused file. */
    public String family() {
        return family;
    }

    /** Why it was refused. */
    public String reason() {
        return reason;
    }
}
