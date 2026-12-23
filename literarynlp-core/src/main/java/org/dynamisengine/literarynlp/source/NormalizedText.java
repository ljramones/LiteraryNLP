package org.dynamisengine.literarynlp.source;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;

/**
 * A normalised view of a text that remembers where every normalised character came from.
 *
 * <p>Normalisation is only ever used to <em>find</em> things. Results are always mapped back to
 * the exact original text through {@link #toOriginal(int, int)}, so nothing the library reports
 * quotes normalised text as if it were the author's.
 */
public final class NormalizedText {
    /** Independent foldings; combine as needed. */
    public enum Fold {
        /** Canonical decomposition (NFD), so precomposed and decomposed accents compare equal. */
        CANONICAL,
        /** Remove accents entirely after decomposition ("Zoë" and "Zoe" compare equal). */
        DIACRITICS,
        /** Lower-case with the root locale. */
        CASE,
        /** Curly, low and prime quotation marks fold to the ASCII apostrophe or double quote. */
        QUOTES,
        /** En dash, em dash, horizontal bar and minus fold to a hyphen-minus. */
        DASHES,
        /** Runs of whitespace, including CR LF and no-break spaces, fold to one space. */
        WHITESPACE,
        /** The ellipsis character folds to three full stops. */
        ELLIPSIS
    }

    /** The foldings used to locate an author's quotation when no exact match exists. */
    public static final Set<Fold> QUOTATION = java.util.Collections.unmodifiableSet(
            EnumSet.of(Fold.CANONICAL, Fold.QUOTES, Fold.DASHES, Fold.WHITESPACE, Fold.ELLIPSIS));

    private final String original;
    private final String normalized;
    private final int[] originStart;
    private final int[] originEnd;

    private NormalizedText(String original, String normalized, int[] originStart, int[] originEnd) {
        this.original = original;
        this.normalized = normalized;
        this.originStart = originStart;
        this.originEnd = originEnd;
    }

    /** Normalises {@code text} with the given foldings, keeping the origin of each output character. */
    public static NormalizedText of(String text, Set<Fold> folds) {
        StringBuilder out = new StringBuilder(text.length());
        int[] starts = new int[Math.max(16, text.length() * 2)];
        int[] ends = new int[starts.length];
        int n = 0;
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            int len = Character.charCount(cp);
            if (folds.contains(Fold.WHITESPACE) && isSpace(cp)) {
                if (n > 0 && out.charAt(n - 1) == ' ') {
                    ends[n - 1] = i + len;
                } else {
                    if (n == starts.length) {
                        starts = Arrays.copyOf(starts, n * 2);
                        ends = Arrays.copyOf(ends, n * 2);
                    }
                    out.append(' ');
                    starts[n] = i;
                    ends[n] = i + len;
                    n++;
                }
                i += len;
                continue;
            }
            String piece = foldCodePoint(cp, folds);
            if (piece.isEmpty()) {
                if (n > 0) {
                    ends[n - 1] = i + len;
                }
            }
            for (int k = 0; k < piece.length(); k++) {
                if (n == starts.length) {
                    starts = Arrays.copyOf(starts, n * 2);
                    ends = Arrays.copyOf(ends, n * 2);
                }
                out.append(piece.charAt(k));
                starts[n] = i;
                ends[n] = i + len;
                n++;
            }
            i += len;
        }
        return new NormalizedText(text, out.toString(), Arrays.copyOf(starts, n), Arrays.copyOf(ends, n));
    }

    /** Normalises a query string the same way, without keeping origins. */
    public static String normalize(String text, Set<Fold> folds) {
        return of(text, folds).normalized();
    }

    /** The exact original text. */
    public String original() {
        return original;
    }

    /** The normalised text. */
    public String normalized() {
        return normalized;
    }

    /**
     * Maps a normalised half-open span back to the original text. The end is extended over any
     * marks the normalisation dropped, so a match never ends inside a character.
     */
    public int[] toOriginal(int normStart, int normEnd) {
        if (normStart < 0 || normEnd > normalized.length() || normEnd < normStart) {
            throw new IndexOutOfBoundsException("normalised span [" + normStart + "," + normEnd + ")");
        }
        if (normStart == normEnd) {
            int at = normStart < originStart.length ? originStart[normStart] : original.length();
            return new int[] {at, at};
        }
        return new int[] {originStart[normStart], originEnd[normEnd - 1]};
    }

    private static boolean isSpace(int cp) {
        return Character.isWhitespace(cp) || cp == 0x00A0 || cp == 0x2007 || cp == 0x202F;
    }

    private static String foldCodePoint(int cp, Set<Fold> folds) {
        if (folds.contains(Fold.QUOTES)) {
            switch (cp) {
                case 0x201C, 0x201D, 0x201E, 0x201F, 0x00AB, 0x00BB, 0x2033 -> {
                    return "\"";
                }
                case 0x2018, 0x2019, 0x201A, 0x201B, 0x2032, 0x0060, 0x00B4 -> {
                    return "'";
                }
                default -> {
                }
            }
        }
        if (folds.contains(Fold.DASHES)) {
            switch (cp) {
                case 0x2010, 0x2011, 0x2012, 0x2013, 0x2014, 0x2015, 0x2212 -> {
                    return "-";
                }
                default -> {
                }
            }
        }
        if (folds.contains(Fold.ELLIPSIS) && cp == 0x2026) {
            return "...";
        }
        String piece = new String(Character.toChars(cp));
        if (folds.contains(Fold.CANONICAL) || folds.contains(Fold.DIACRITICS)) {
            piece = Normalizer.normalize(piece, Normalizer.Form.NFD);
        }
        if (folds.contains(Fold.DIACRITICS)) {
            StringBuilder kept = new StringBuilder(piece.length());
            for (int k = 0; k < piece.length(); k++) {
                char c = piece.charAt(k);
                if (Character.getType(c) != Character.NON_SPACING_MARK) {
                    kept.append(c);
                }
            }
            piece = kept.toString();
        }
        if (folds.contains(Fold.CASE)) {
            piece = piece.toLowerCase(Locale.ROOT);
        }
        return piece;
    }
}
