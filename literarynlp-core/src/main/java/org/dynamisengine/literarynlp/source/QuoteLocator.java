package org.dynamisengine.literarynlp.source;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Finds the exact passage an author (or a tool) quotes, inside an explicit scope.
 *
 * <p>An exact UTF-16 match is tried first. Only if none exists, and the request allows it, the
 * locator matches under {@link NormalizedText#QUOTATION} foldings (curly versus straight quotes,
 * dashes, ellipses, whitespace and composed versus decomposed accents) and maps the hit back to the
 * original text. Repeated wording is never guessed: several matches yield {@link Ambiguous}, unless
 * the request names an occurrence or a surrounding context that singles one out.
 */
public final class QuoteLocator {
    private QuoteLocator() {
    }

    /**
     * A request to locate a passage.
     *
     * @param text          the passage to find; must contain a non-space character
     * @param scopeId       a chapter or paragraph id, or {@code null} for the whole book
     * @param occurrence    1-based occurrence within the scope, or {@code null}
     * @param before        text that must immediately precede the passage (whitespace-tolerant), or {@code null}
     * @param after         text that must immediately follow the passage (whitespace-tolerant), or {@code null}
     * @param allowFolding  whether to fall back to normalised matching
     * @param ignoreCase    whether the normalised fallback also ignores case
     */
    public record Request(String text, String scopeId, Integer occurrence, String before, String after,
                          boolean allowFolding, boolean ignoreCase) {
        /** Validates the request shape. */
        public Request {
            Objects.requireNonNull(text, "text");
        }

        /** Exact-or-folded search over the whole book. */
        public static Request of(String text) {
            return new Request(text, null, null, null, null, true, false);
        }

        /** The same request restricted to a chapter or paragraph. */
        public Request in(String scope) {
            return new Request(text, scope, occurrence, before, after, allowFolding, ignoreCase);
        }

        /** The same request asking for the n-th occurrence (1-based). */
        public Request occurrence(int n) {
            return new Request(text, scopeId, n, before, after, allowFolding, ignoreCase);
        }

        /** The same request with surrounding context. */
        public Request context(String precededBy, String followedBy) {
            return new Request(text, scopeId, occurrence, precededBy, followedBy, allowFolding, ignoreCase);
        }

        /** The same request without normalised fallback. */
        public Request exactOnly() {
            return new Request(text, scopeId, occurrence, before, after, false, ignoreCase);
        }
    }

    /** Result of a lookup. */
    public sealed interface Resolution permits Resolved, Ambiguous, NotFound, Rejected {
    }

    /**
     * Exactly one passage matched.
     *
     * @param citation   the passage in the original text
     * @param folded     whether normalised matching was needed
     * @param totalMatches how many matches existed before disambiguation
     */
    public record Resolved(Citation citation, boolean folded, int totalMatches) implements Resolution {
    }

    /**
     * Several passages matched and nothing in the request singles one out.
     *
     * @param candidates every match in reading order
     * @param folded     whether normalised matching was needed
     */
    public record Ambiguous(List<Citation> candidates, boolean folded) implements Resolution {
        /** Defensive copy. */
        public Ambiguous {
            candidates = List.copyOf(candidates);
        }
    }

    /**
     * Nothing matched.
     *
     * @param reason explanation
     */
    public record NotFound(String reason) implements Resolution {
    }

    /**
     * The request itself is unusable (blank text, unknown scope, bad occurrence).
     *
     * @param reason explanation
     */
    public record Rejected(String reason) implements Resolution {
    }

    /** Resolves a request against a book. */
    public static Resolution resolve(Book book, Request request) {
        if (request.text().isBlank()) {
            return new Rejected("the quotation is empty or only whitespace");
        }
        if (request.occurrence() != null && request.occurrence() < 1) {
            return new Rejected("occurrence must be 1 or more");
        }
        List<Paragraph> scope = scope(book, request.scopeId());
        if (scope == null) {
            return new Rejected("no chapter or paragraph with id " + request.scopeId());
        }
        boolean folded = false;
        List<Citation> matches = exactMatches(book, scope, request.text());
        if (matches.isEmpty() && request.allowFolding()) {
            Set<NormalizedText.Fold> folds = EnumSet.copyOf(NormalizedText.QUOTATION);
            if (request.ignoreCase()) {
                folds.add(NormalizedText.Fold.CASE);
            }
            matches = foldedMatches(book, scope, request.text(), folds);
            folded = true;
        }
        int total = matches.size();
        if (total == 0) {
            return new NotFound("no " + (request.allowFolding() ? "exact or normalised " : "exact ") + "match in "
                    + (request.scopeId() == null ? "the book" : request.scopeId()));
        }
        List<Citation> filtered = new ArrayList<>();
        for (Citation c : matches) {
            if (contextMatches(book, c, request.before(), request.after())) {
                filtered.add(c);
            }
        }
        if (filtered.isEmpty()) {
            return new NotFound(total + " match(es) found but none has the requested context");
        }
        if (request.occurrence() != null) {
            if (request.occurrence() > filtered.size()) {
                return new NotFound("occurrence " + request.occurrence() + " requested but only " + filtered.size() + " found");
            }
            return new Resolved(filtered.get(request.occurrence() - 1), folded, total);
        }
        if (filtered.size() == 1) {
            return new Resolved(filtered.getFirst(), folded, total);
        }
        return new Ambiguous(filtered, folded);
    }

    private static List<Paragraph> scope(Book book, String scopeId) {
        if (scopeId == null) {
            return book.paragraphs();
        }
        var chapter = book.chapter(scopeId);
        if (chapter.isPresent()) {
            return chapter.get().paragraphs();
        }
        return book.paragraph(scopeId).map(List::of).orElse(null);
    }

    private static List<Citation> exactMatches(Book book, List<Paragraph> scope, String needle) {
        List<Citation> out = new ArrayList<>();
        for (Paragraph p : scope) {
            String text = p.text();
            for (int at = text.indexOf(needle); at >= 0; at = text.indexOf(needle, at + 1)) {
                int end = at + needle.length();
                if (TextUnits.isBoundary(text, at) && TextUnits.isBoundary(text, end)) {
                    out.add(Citations.of(book, p.id(), at, end));
                }
            }
        }
        return out;
    }

    private static List<Citation> foldedMatches(Book book, List<Paragraph> scope, String needle, Set<NormalizedText.Fold> folds) {
        String query = NormalizedText.normalize(needle, folds).strip();
        List<Citation> out = new ArrayList<>();
        if (query.isEmpty()) {
            return out;
        }
        for (Paragraph p : scope) {
            NormalizedText view = NormalizedText.of(p.text(), folds);
            String hay = view.normalized();
            for (int at = hay.indexOf(query); at >= 0; at = hay.indexOf(query, at + 1)) {
                int[] span = view.toOriginal(at, at + query.length());
                if (TextUnits.isBoundary(p.text(), span[0]) && TextUnits.isBoundary(p.text(), span[1])) {
                    Citation c = Citations.of(book, p.id(), span[0], span[1]);
                    if (out.isEmpty() || !out.getLast().equals(c)) {
                        out.add(c);
                    }
                }
            }
        }
        return out;
    }

    private static boolean contextMatches(Book book, Citation c, String before, String after) {
        String text = book.paragraph(c.paragraphId()).orElseThrow().text();
        Set<NormalizedText.Fold> folds = NormalizedText.QUOTATION;
        if (before != null && !before.isBlank()) {
            String left = NormalizedText.normalize(text.substring(0, c.start()), folds).stripTrailing();
            String want = NormalizedText.normalize(before, folds).strip();
            if (!left.endsWith(want)) {
                return false;
            }
        }
        if (after != null && !after.isBlank()) {
            String right = NormalizedText.normalize(text.substring(c.end()), folds).stripLeading();
            String want = NormalizedText.normalize(after, folds).strip();
            return right.startsWith(want);
        }
        return true;
    }
}
