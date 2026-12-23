package org.dynamisengine.literarynlp.span;

import java.text.BreakIterator;
import java.util.Arrays;
import java.util.Locale;

/**
 * Extended grapheme cluster boundaries (Unicode UAX #29) from the JDK's character break iterator,
 * which since JDK 20 follows the extended rules (regional-indicator pairs, emoji ZWJ sequences, CRLF,
 * Hangul syllables, Indic conjuncts). The locale is fixed to {@link Locale#ROOT}.
 */
public final class Graphemes {
    private Graphemes() {
    }

    /** Boundaries as ascending UTF-16 indices, including 0 and {@code text.length()}. */
    public static int[] boundaries(String text) {
        BreakIterator it = BreakIterator.getCharacterInstance(Locale.ROOT);
        it.setText(text);
        int[] out = new int[Math.max(2, text.length() + 1)];
        int n = 0;
        for (int b = it.first(); b != BreakIterator.DONE; b = it.next()) {
            out[n++] = b;
        }
        return Arrays.copyOf(out, n);
    }

    /** Number of extended grapheme clusters. */
    public static int count(String text) {
        return text.isEmpty() ? 0 : boundaries(text).length - 1;
    }

    /** True when a UTF-16 index is a grapheme boundary of the text. */
    public static boolean isBoundary(String text, int utf16Index) {
        if (utf16Index < 0 || utf16Index > text.length()) {
            return false;
        }
        return Arrays.binarySearch(boundaries(text), utf16Index) >= 0;
    }
}
