package org.dynamisengine.literarynlp.span;

import java.util.List;
import java.util.Objects;

/**
 * SRC-04 result of binding a verbatim quotation to source bytes. Binding proves wording only, never
 * that the passage supports a claim.
 *
 * @param status     the binding status
 * @param matches    every candidate span in reading order (one for a bound quotation)
 * @param provenance how the binding was established
 * @param display    the verified original wording to display, or null unless exactly one span is bound
 * @param notes      recorded mismatches or ambiguities, free of private prose beyond the quotation
 */
public record QuoteBinding(Kind status, List<ItemSpan> matches, Provenance provenance, String display,
                           List<String> notes) {

    /** Binding status. */
    public enum Kind {
        /** One exact byte-for-byte match on grapheme boundaries. */
        EXACT,
        /** One match only after per-cluster NFC normalisation; display shows the original bytes. */
        NORMALIZATION_EQUIVALENT,
        /** Several matches; context or explicit selection is needed. */
        AMBIGUOUS,
        /** No match in the allowed passages. */
        UNBOUND,
        /** The supplied span belongs to a revision that is no longer current. */
        STALE
    }

    /** How a binding was established. */
    public enum Provenance {
        /** A search of the allowed passages. */
        SEARCH,
        /** A reported external offset, verified against the exact bytes. */
        REPORTED_OFFSET,
        /** A reported offset did not match; a unique match elsewhere was found locally. */
        LOCALLY_REPAIRED,
        /** Several matches; the caller's context strings selected one. */
        CONTEXT,
        /** Several matches; the caller explicitly selected one by ordinal. */
        EXPLICIT_SELECTION
    }

    /** Validates and copies. */
    public QuoteBinding {
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(provenance, "provenance");
        matches = List.copyOf(matches);
        notes = List.copyOf(notes);
        boolean bound = status == Kind.EXACT || status == Kind.NORMALIZATION_EQUIVALENT;
        if (bound != (matches.size() == 1 && display != null)) {
            throw new IllegalArgumentException("a bound quotation has exactly one span and its original wording");
        }
    }

    /** True for EXACT and NORMALIZATION_EQUIVALENT. */
    public boolean bound() {
        return status == Kind.EXACT || status == Kind.NORMALIZATION_EQUIVALENT;
    }

    /** The single bound span. */
    public ItemSpan span() {
        if (!bound()) {
            throw new IllegalStateException("quotation is " + status);
        }
        return matches.getFirst();
    }
}
