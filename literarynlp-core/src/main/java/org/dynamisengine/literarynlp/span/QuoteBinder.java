package org.dynamisengine.literarynlp.span;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.dynamisengine.literarynlp.contract.Outcome;
import org.dynamisengine.literarynlp.contract.Status;

/**
 * SRC-04 Java-side binding of supplied verbatim quotations to named, allowed passages. Matches must
 * start and end on extended grapheme cluster boundaries and stay within one paragraph (a line of the
 * item); cross-paragraph evidence is an ordered list of spans. One match binds; none is
 * {@code UNBOUND}; several are {@code AMBIGUOUS} until context or explicit selection resolves them.
 * Exact matches are always preferred; per-cluster NFC equivalence is tried only when there is none,
 * and its display is the original bytes. Text alone never carries a prior decision: rebinding a stale
 * span reports {@code STALE} and returns any new location only as a separate proposal.
 */
public final class QuoteBinder {

    private QuoteBinder() {
    }

    /**
     * Optional disambiguation.
     *
     * @param before    text that must immediately precede the match, or null
     * @param after     text that must immediately follow the match, or null
     * @param selection 1-based explicit choice among the candidates in reading order, or null
     */
    public record Options(String before, String after, Integer selection) {
        /** No context and no selection. */
        public static final Options NONE = new Options(null, null, null);
    }

    /** Binds a quotation within the allowed items, in their given order. */
    public static Outcome<QuoteBinding> bind(List<TextItem> allowed, String quote, Options options) {
        Outcome.Refused<QuoteBinding> invalid = validate(quote);
        if (invalid != null) {
            return invalid;
        }
        List<ItemSpan> exact = new ArrayList<>();
        for (TextItem item : allowed) {
            String text = item.text();
            int[] g = item.graphemeBoundaries();
            for (int at = text.indexOf(quote); at >= 0; at = text.indexOf(quote, at + 1)) {
                int end = at + quote.length();
                if (Arrays.binarySearch(g, at) >= 0 && Arrays.binarySearch(g, end) >= 0) {
                    exact.add(new ItemSpan(item.key(), item.revision(), item.spanOfUtf16(at, end)));
                }
            }
        }
        if (!exact.isEmpty()) {
            return Outcome.complete(choose(allowed, exact, QuoteBinding.Kind.EXACT, options, List.of()));
        }
        String nq = SearchForm.normalize(quote);
        List<ItemSpan> equivalent = new ArrayList<>();
        List<String> notes = new ArrayList<>();
        for (TextItem item : allowed) {
            SearchForm f = SearchForm.of(item);
            String text = f.text();
            for (int at = text.indexOf(nq); at >= 0; at = text.indexOf(nq, at + 1)) {
                ByteSpan s = f.original(at, at + nq.length());
                if (s == null) {
                    notes.add("a normalised match in " + item.key() + " does not map to whole original characters");
                    continue;
                }
                equivalent.add(new ItemSpan(item.key(), item.revision(), s));
            }
        }
        if (!equivalent.isEmpty()) {
            return Outcome.complete(choose(allowed, equivalent, QuoteBinding.Kind.NORMALIZATION_EQUIVALENT, options,
                    notes));
        }
        return Outcome.complete(new QuoteBinding(QuoteBinding.Kind.UNBOUND, List.of(), QuoteBinding.Provenance.SEARCH,
                null, notes));
    }

    /**
     * Verifies a span reported by an external tool. An exact match on the same revision binds with
     * {@code REPORTED_OFFSET}. A span on a revision no longer present is {@code STALE}. A mismatch on
     * the current revision is recorded, and a unique exact match elsewhere binds with
     * {@code LOCALLY_REPAIRED} provenance.
     */
    public static Outcome<QuoteBinding> verifyReported(List<TextItem> allowed, ItemSpan reported, String quote) {
        Outcome.Refused<QuoteBinding> invalid = validate(quote);
        if (invalid != null) {
            return invalid;
        }
        TextItem item = allowed.stream().filter(i -> i.key().equals(reported.item())).findFirst().orElse(null);
        if (item == null) {
            return Outcome.refused(Status.OUT_OF_SCOPE, "the reported span names an item outside the allowed passages");
        }
        if (!item.revision().equals(reported.revision())) {
            return Outcome.complete(new QuoteBinding(QuoteBinding.Kind.STALE, List.of(reported),
                    QuoteBinding.Provenance.REPORTED_OFFSET, null,
                    List.of("reported on another revision; any current location is a separate proposal")));
        }
        Outcome<String> slice = item.slice(reported.span(), true);
        if (slice.isComplete() && slice.value().equals(quote)) {
            return Outcome.complete(new QuoteBinding(QuoteBinding.Kind.EXACT, List.of(reported),
                    QuoteBinding.Provenance.REPORTED_OFFSET, slice.value(), List.of()));
        }
        String mismatch = "reported span " + reported.span() + " does not hold the quotation";
        Outcome<QuoteBinding> searched = bind(allowed, quote, Options.NONE);
        QuoteBinding b = searched.value();
        List<String> notes = new ArrayList<>(b.notes());
        notes.addFirst(mismatch);
        if (b.bound()) {
            return Outcome.complete(new QuoteBinding(b.status(), b.matches(), QuoteBinding.Provenance.LOCALLY_REPAIRED,
                    b.display(), notes));
        }
        return Outcome.complete(new QuoteBinding(b.status(), b.matches(), b.provenance(), null, notes));
    }

    /** Re-checks a previously bound span against the current items: unchanged, or {@code STALE}. */
    public static QuoteBinding recheck(Map<String, TextItem> current, ItemSpan bound, String quote) {
        TextItem item = current.get(bound.item());
        if (item == null || !item.revision().equals(bound.revision())) {
            return new QuoteBinding(QuoteBinding.Kind.STALE, List.of(bound), QuoteBinding.Provenance.REPORTED_OFFSET,
                    null, List.of(item == null ? "item no longer visible" : "item revised since binding"));
        }
        Outcome<String> s = item.slice(bound.span(), true);
        if (s.isComplete() && s.value().equals(quote)) {
            return new QuoteBinding(QuoteBinding.Kind.EXACT, List.of(bound), QuoteBinding.Provenance.REPORTED_OFFSET,
                    s.value(), List.of());
        }
        return new QuoteBinding(QuoteBinding.Kind.UNBOUND, List.of(), QuoteBinding.Provenance.REPORTED_OFFSET, null,
                List.of("span no longer holds the quotation"));
    }

    private static Outcome.Refused<QuoteBinding> validate(String quote) {
        if (quote == null || quote.isEmpty()) {
            return new Outcome.Refused<>(Status.INVALID_INPUT, "empty quotation");
        }
        for (int i = 0; i < quote.length(); i++) {
            char c = quote.charAt(i);
            if (Character.isHighSurrogate(c) && i + 1 < quote.length() && Character.isLowSurrogate(quote.charAt(i + 1))) {
                i++;
            } else if (Character.isSurrogate(c)) {
                return new Outcome.Refused<>(Status.INVALID_INPUT, "quotation contains an unpaired surrogate");
            } else if (c == '\n' || c == '\r' || c == '\u2029') {
                return new Outcome.Refused<>(Status.INVALID_INPUT,
                        "a quotation cannot cross a paragraph boundary; cite an ordered list of spans");
            }
        }
        return null;
    }

    private static QuoteBinding choose(List<TextItem> allowed, List<ItemSpan> found, QuoteBinding.Kind kind,
                                       Options options, List<String> notes) {
        List<ItemSpan> candidates = found;
        QuoteBinding.Provenance prov = QuoteBinding.Provenance.SEARCH;
        if (options.before() != null || options.after() != null) {
            List<ItemSpan> filtered = new ArrayList<>();
            for (ItemSpan s : found) {
                TextItem item = find(allowed, s.item());
                int[] u = item.utf16Range(s.span());
                String t = item.text();
                boolean ok = (options.before() == null || t.substring(0, u[0]).endsWith(options.before()))
                        && (options.after() == null || t.startsWith(options.after(), u[1]));
                if (ok) {
                    filtered.add(s);
                }
            }
            if (filtered.isEmpty()) {
                return new QuoteBinding(QuoteBinding.Kind.UNBOUND, List.of(), QuoteBinding.Provenance.CONTEXT, null,
                        List.of(found.size() + " match(es), none with the requested context"));
            }
            if (found.size() > 1) {
                prov = QuoteBinding.Provenance.CONTEXT;
            }
            candidates = filtered;
        }
        if (options.selection() != null) {
            int n = options.selection();
            if (n < 1 || n > candidates.size()) {
                return new QuoteBinding(QuoteBinding.Kind.UNBOUND, List.of(), QuoteBinding.Provenance.EXPLICIT_SELECTION,
                        null, List.of("selection " + n + " of " + candidates.size() + " candidate(s)"));
            }
            ItemSpan s = candidates.get(n - 1);
            return new QuoteBinding(kind, List.of(s), candidates.size() > 1 ? QuoteBinding.Provenance.EXPLICIT_SELECTION
                    : prov, display(allowed, s), notes);
        }
        if (candidates.size() == 1) {
            return new QuoteBinding(kind, candidates, prov, display(allowed, candidates.getFirst()), notes);
        }
        return new QuoteBinding(QuoteBinding.Kind.AMBIGUOUS, candidates, prov, null, notes);
    }

    private static String display(List<TextItem> allowed, ItemSpan s) {
        return find(allowed, s.item()).slice(s.span(), true).value();
    }

    private static TextItem find(List<TextItem> allowed, String key) {
        for (TextItem t : allowed) {
            if (t.key().equals(key)) {
                return t;
            }
        }
        throw new IllegalStateException("item " + key + " vanished");
    }
}
