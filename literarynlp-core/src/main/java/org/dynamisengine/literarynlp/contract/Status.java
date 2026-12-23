package org.dynamisengine.literarynlp.contract;

import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * API-02 stable wire statuses for results that are not simply complete. This is deliberately a value
 * type, not an exhaustive enum: later versions may add statuses. <b>Evolution policy:</b> a consumer
 * must handle a status it does not recognise ({@link #isKnown()} false) as a refusal and must not
 * treat it as success; wire names never change meaning.
 *
 * @param wire the stable upper-case wire name
 */
public record Status(String wire) {
    private static final Pattern WIRE = Pattern.compile("[A-Z][A-Z0-9_]{1,63}");

    /** Nothing matched within the permitted scope. */
    public static final Status NO_MATCH = new Status("NO_MATCH");
    /** The answer is not known from the permitted evidence. */
    public static final Status UNKNOWN = new Status("UNKNOWN");
    /** More than one candidate fits; none is chosen. */
    public static final Status AMBIGUOUS = new Status("AMBIGUOUS");
    /** Competing writes, incompatible evidence or a retry with different content. */
    public static final Status CONFLICT = new Status("CONFLICT");
    /** Bound to a revision, head or generation that is no longer current. */
    public static final Status STALE = new Status("STALE");
    /** Outside the caller's scope (restricted audiences see {@link #NO_MATCH} instead). */
    public static final Status OUT_OF_SCOPE = new Status("OUT_OF_SCOPE");
    /** A capability, format or critical extension this version does not support. */
    public static final Status UNSUPPORTED = new Status("UNSUPPORTED");
    /** The request itself is malformed. */
    public static final Status INVALID_INPUT = new Status("INVALID_INPUT");
    /** A declared budget (time, tokens, calls, memory, size) would be exceeded. */
    public static final Status BUDGET_EXCEEDED = new Status("BUDGET_EXCEEDED");
    /** The caller cancelled before the work committed. */
    public static final Status CANCELLED = new Status("CANCELLED");
    /** A required provider is not installed, not enabled or not admitted by the plan. */
    public static final Status PROVIDER_UNAVAILABLE = new Status("PROVIDER_UNAVAILABLE");

    /** The statuses this version defines, in wire-name order. */
    public static final List<Status> KNOWN = List.of(AMBIGUOUS, BUDGET_EXCEEDED, CANCELLED, CONFLICT, INVALID_INPUT,
            NO_MATCH, OUT_OF_SCOPE, PROVIDER_UNAVAILABLE, STALE, UNKNOWN, UNSUPPORTED);

    /** Validates the wire name's shape (any well-formed name is accepted so newer statuses can be read). */
    public Status {
        Objects.requireNonNull(wire, "wire");
        if (!WIRE.matcher(wire).matches()) {
            throw new IllegalArgumentException("malformed status wire name");
        }
    }

    /** Reads a wire name; unknown well-formed names are preserved. */
    public static Status fromWire(String wire) {
        return new Status(wire);
    }

    /** True when this version defines the status. */
    public boolean isKnown() {
        return KNOWN.contains(this);
    }

    /**
     * The status a restricted audience may see. Existence-revealing distinctions collapse: anything
     * out of scope looks like no match, and conflicts or staleness caused by hidden material are not
     * distinguished from an unknown answer.
     */
    public Status restricted() {
        if (equals(OUT_OF_SCOPE)) {
            return NO_MATCH;
        }
        return this;
    }

    @Override
    public String toString() {
        return wire;
    }
}
