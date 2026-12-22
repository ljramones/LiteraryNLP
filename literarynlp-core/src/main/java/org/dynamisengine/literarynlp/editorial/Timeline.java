package org.dynamisengine.literarynlp.editorial;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import org.dynamisengine.literarynlp.events.TimeExpression;
import org.dynamisengine.literarynlp.source.Evidence;
import org.dynamisengine.literarynlp.text.SegmentedParagraph;
import org.dynamisengine.literarynlp.text.Segmenter;

/**
 * Resolves written dates to calendar dates by simple arithmetic. A date written without a year takes
 * the year of the latest explicit date before it in reading order (a birth year does not count), and
 * the inference is recorded with its evidence. Era dates are never converted.
 */
public final class Timeline {

    /**
     * A resolved date.
     *
     * @param expression   the written expression
     * @param date         the calendar date
     * @param yearInferred whether the year came from context
     * @param yearSource   the expression the year came from, when inferred
     */
    public record Resolved(TimeExpression expression, LocalDate date, boolean yearInferred, TimeExpression yearSource) {
    }

    private final List<TimeExpression> expressions;
    private final Map<TimeExpression, Resolved> resolved = new IdentityHashMap<>();
    private final Map<TimeExpression, Integer> narrativeYear = new IdentityHashMap<>();
    private final Map<TimeExpression, TimeExpression> narrativeYearSource = new IdentityHashMap<>();

    private Timeline(List<TimeExpression> expressions, Segmenter.SegmentedBook seg) {
        this.expressions = List.copyOf(expressions);
        Integer year = null;
        TimeExpression source = null;
        for (TimeExpression t : expressions) {
            narrativeYear.put(t, year);
            narrativeYearSource.put(t, source);
            if (t.year() != null && (t.kind() == TimeExpression.Kind.ABSOLUTE || t.kind() == TimeExpression.Kind.MONTH)) {
                year = t.year();
                source = t;
            } else if (t.kind() == TimeExpression.Kind.YEAR && !isBirth(t, seg)) {
                year = t.year();
                source = t;
            }
            if (t.kind() == TimeExpression.Kind.ABSOLUTE) {
                resolved.put(t, new Resolved(t, safeDate(t.year(), t.month(), t.day()), false, null));
            } else if (t.kind() == TimeExpression.Kind.ABSOLUTE_NO_YEAR && narrativeYear.get(t) != null) {
                resolved.put(t, new Resolved(t, safeDate(narrativeYear.get(t), t.month(), t.day()), true,
                        narrativeYearSource.get(t)));
            }
        }
    }

    /** Builds a timeline over expressions in reading order. */
    public static Timeline of(List<TimeExpression> expressions, Segmenter.SegmentedBook seg) {
        return new Timeline(expressions, seg);
    }

    private static boolean isBirth(TimeExpression t, Segmenter.SegmentedBook seg) {
        SegmentedParagraph p = seg.paragraph(t.citation().paragraphId());
        int tok = p.tokenStartingAt(t.citation().start());
        return tok >= 2 && p.tokens().get(tok - 2).key().equals("born");
    }

    private static LocalDate safeDate(Integer y, Integer m, Integer d) {
        if (y == null || m == null || d == null) {
            return null;
        }
        try {
            return LocalDate.of(y, m, d);
        } catch (java.time.DateTimeException e) {
            return null;
        }
    }

    /** The resolved date of an expression, or null. */
    public Resolved resolve(TimeExpression t) {
        Resolved r = resolved.get(t);
        return r != null && r.date() != null ? r : null;
    }

    /** The year in force at an expression (from earlier explicit dates), or null. */
    public Integer narrativeYearAt(TimeExpression t) {
        return narrativeYear.get(t);
    }

    /** The narrative year in force at a paragraph position, with the expression that set it, or null. */
    public TimeExpression yearSourceBefore(int paragraphIndex, int offset, Segmenter.SegmentedBook seg) {
        TimeExpression source = null;
        for (TimeExpression t : expressions) {
            int pi = seg.paragraph(t.citation().paragraphId()).globalIndex();
            if (pi > paragraphIndex || pi == paragraphIndex && t.citation().start() >= offset) {
                break;
            }
            if (t.year() != null && (t.kind() == TimeExpression.Kind.ABSOLUTE || t.kind() == TimeExpression.Kind.MONTH)
                    || t.kind() == TimeExpression.Kind.YEAR && !isBirth(t, seg)) {
                source = t;
            }
        }
        return source;
    }

    /**
     * The point the story has reached before a paragraph position: the latest resolved date the
     * narration gives before it, ignoring dates in dialogue (plans, memories) and the dates of
     * documents ("a letter dated 2 March"), or null.
     */
    public Resolved latestBefore(int paragraphIndex, int offset, Segmenter.SegmentedBook seg) {
        Resolved best = null;
        for (TimeExpression t : expressions) {
            int pi = seg.paragraph(t.citation().paragraphId()).globalIndex();
            if (pi > paragraphIndex || pi == paragraphIndex && t.citation().start() >= offset) {
                break;
            }
            Resolved r = resolve(t);
            if (r != null && !isDocumentDate(t, seg) && !inDialogue(t, seg)
                    && (best == null || !r.date().isBefore(best.date()))) {
                best = r;
            }
        }
        return best;
    }

    /** Whether an expression sits inside a quotation. */
    public static boolean inDialogue(TimeExpression t, Segmenter.SegmentedBook seg) {
        SegmentedParagraph p = seg.paragraph(t.citation().paragraphId());
        int tok = p.tokenStartingAt(t.citation().start());
        return tok >= 0 && p.inQuote(tok);
    }

    /** Whether a date is the date of a document ("dated 2 March") rather than of the story's present. */
    public static boolean isDocumentDate(TimeExpression t, Segmenter.SegmentedBook seg) {
        SegmentedParagraph p = seg.paragraph(t.citation().paragraphId());
        int tok = p.tokenStartingAt(t.citation().start());
        for (int i = Math.max(0, tok - 2); i < tok; i++) {
            if (p.tokens().get(i).key().equals("dated")) {
                return true;
            }
        }
        return false;
    }

    /** Findings for every year supplied from context. */
    public List<Finding> yearInferences() {
        List<Finding> out = new ArrayList<>();
        for (TimeExpression t : expressions) {
            Resolved r = resolve(t);
            if (r == null || !r.yearInferred()) {
                continue;
            }
            Map<String, Object> d = new java.util.LinkedHashMap<>();
            d.put("written", t.citation().text());
            d.put("resolved", r.date().toString());
            out.add(new Finding("year:" + t.citation().locator(), Finding.Kind.YEAR_INFERRED, Finding.Severity.INFO,
                    "'" + t.citation().text() + "' has no year; " + r.date().getYear() + " is taken from the latest dated passage",
                    List.of(), List.of(Evidence.supports("WRITTEN_WITHOUT_YEAR", "date as written", t.citation()),
                    Evidence.supports("YEAR_SOURCE", "latest explicit year", r.yearSource().citation())), d));
        }
        return out;
    }
}
