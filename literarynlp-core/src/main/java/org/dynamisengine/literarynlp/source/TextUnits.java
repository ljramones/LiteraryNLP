package org.dynamisengine.literarynlp.source;

import java.nio.charset.StandardCharsets;

/**
 * Conversions between the three offset units LiteraryNLP reports.
 *
 * <p>Internally every offset is a UTF-16 code-unit index into a paragraph's exact text, half-open
 * ({@code [start, end)}). At the boundaries the library also reports Unicode code-point indices
 * (what Python strings use, so BookNLP output is in this unit) and UTF-8 byte indices (what files
 * on disk use). All three are zero-based and relative to the start of the paragraph.
 *
 * <p>An index is a valid boundary when it does not fall between the two halves of a surrogate
 * pair, between a carriage return and its line feed, or before a combining mark, variation selector
 * or zero-width joiner that belongs to the preceding character. Citations must start and end on
 * valid boundaries.
 */
public final class TextUnits {
    private TextUnits() {
    }

    /** Returns the code-point index for a UTF-16 index; the index must not split a surrogate pair. */
    public static int codePointIndex(String text, int utf16Index) {
        checkRange(text, utf16Index);
        if (splitsSurrogatePair(text, utf16Index)) {
            throw new IllegalArgumentException("UTF-16 index " + utf16Index + " splits a surrogate pair");
        }
        return text.codePointCount(0, utf16Index);
    }

    /** Returns the UTF-16 index for a code-point index. */
    public static int utf16Index(String text, int codePointIndex) {
        int total = text.codePointCount(0, text.length());
        if (codePointIndex < 0 || codePointIndex > total) {
            throw new IndexOutOfBoundsException("code point index " + codePointIndex + " outside [0, " + total + "]");
        }
        return text.offsetByCodePoints(0, codePointIndex);
    }

    /** Returns the UTF-8 byte index for a UTF-16 index; the index must not split a surrogate pair. */
    public static int utf8Index(String text, int utf16Index) {
        checkRange(text, utf16Index);
        if (splitsSurrogatePair(text, utf16Index)) {
            throw new IllegalArgumentException("UTF-16 index " + utf16Index + " splits a surrogate pair");
        }
        int bytes = 0;
        for (int i = 0; i < utf16Index; ) {
            int cp = text.codePointAt(i);
            bytes += utf8Length(cp);
            i += Character.charCount(cp);
        }
        return bytes;
    }

    /** Returns the UTF-16 index for a UTF-8 byte index; the byte index must start a code point. */
    public static int utf16IndexFromUtf8(String text, int utf8Index) {
        if (utf8Index < 0) {
            throw new IndexOutOfBoundsException("negative byte index " + utf8Index);
        }
        int bytes = 0;
        int i = 0;
        while (i < text.length() && bytes < utf8Index) {
            int cp = text.codePointAt(i);
            bytes += utf8Length(cp);
            i += Character.charCount(cp);
        }
        if (bytes != utf8Index) {
            if (bytes < utf8Index) {
                throw new IndexOutOfBoundsException("byte index " + utf8Index + " beyond the text");
            }
            throw new IllegalArgumentException("byte index " + utf8Index + " falls inside a UTF-8 sequence");
        }
        return i;
    }

    /** Number of UTF-8 bytes needed for one code point. */
    public static int utf8Length(int codePoint) {
        if (codePoint < 0x80) {
            return 1;
        } else if (codePoint < 0x800) {
            return 2;
        } else if (codePoint < 0x10000) {
            return 3;
        }
        return 4;
    }

    /** Length of the text in UTF-8 bytes. */
    public static int utf8Length(String text) {
        return text.getBytes(StandardCharsets.UTF_8).length;
    }

    /** True when the index lies strictly between a high and a low surrogate. */
    public static boolean splitsSurrogatePair(String text, int utf16Index) {
        return utf16Index > 0 && utf16Index < text.length()
                && Character.isHighSurrogate(text.charAt(utf16Index - 1))
                && Character.isLowSurrogate(text.charAt(utf16Index));
    }

    /**
     * True when a citation may start or end at this index: inside the text, not inside a surrogate
     * pair, not between CR and LF, and not before a mark that attaches to the preceding character.
     */
    public static boolean isBoundary(String text, int utf16Index) {
        if (utf16Index < 0 || utf16Index > text.length()) {
            return false;
        }
        if (utf16Index == 0 || utf16Index == text.length()) {
            return true;
        }
        if (splitsSurrogatePair(text, utf16Index)) {
            return false;
        }
        if (text.charAt(utf16Index - 1) == '\r' && text.charAt(utf16Index) == '\n') {
            return false;
        }
        return !attachesToPrevious(text.codePointAt(utf16Index));
    }

    /** Combining marks, variation selectors, zero-width joiners and emoji modifiers attach to what precedes them. */
    public static boolean attachesToPrevious(int codePoint) {
        int type = Character.getType(codePoint);
        if (type == Character.NON_SPACING_MARK || type == Character.ENCLOSING_MARK
                || type == Character.COMBINING_SPACING_MARK) {
            return true;
        }
        return codePoint == 0x200D
                || (codePoint >= 0xFE00 && codePoint <= 0xFE0F)
                || (codePoint >= 0xE0100 && codePoint <= 0xE01EF)
                || (codePoint >= 0x1F3FB && codePoint <= 0x1F3FF);
    }

    private static void checkRange(String text, int utf16Index) {
        if (utf16Index < 0 || utf16Index > text.length()) {
            throw new IndexOutOfBoundsException("UTF-16 index " + utf16Index + " outside [0, " + text.length() + "]");
        }
    }
}
