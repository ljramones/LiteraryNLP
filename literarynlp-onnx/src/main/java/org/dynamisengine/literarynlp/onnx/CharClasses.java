package org.dynamisengine.literarynlp.onnx;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Character classes of the Hugging Face {@code BertNormalizer} and {@code BertPreTokenizer}, read from
 * {@code bert-char-classes.txt}.
 *
 * <p>The reference implementation classifies characters with its own Unicode tables, which predate
 * the JDK's: about six hundred code points assigned since Unicode 8.0 are plain letters to it, and
 * four changed category later. Using the captured table instead of {@link Character#getType} keeps
 * the Java tokenizer exact and independent of the JDK's Unicode version. Whitespace uses the stable
 * Unicode {@code White_Space} property, as Rust's {@code char::is_whitespace} does.
 */
final class CharClasses {
    /** Kept inside words. */
    static final byte KEEP = 0;
    /** Removed by {@code clean_text}: controls, format characters, private use, NUL and U+FFFD. */
    static final byte CONTROL = 1;
    /** Removed by {@code strip_accents} after NFD: non-spacing marks. */
    static final byte MARK = 2;
    /** Isolated by the pre-tokenizer: ASCII punctuation and Unicode punctuation. */
    static final byte PUNCTUATION = 3;
    /** Split on by the normaliser and the pre-tokenizer (informational; see {@link #isWhitespace}). */
    static final byte WHITESPACE = 4;

    private static final String RESOURCE = "bert-char-classes.txt";
    private static final CharClasses INSTANCE = load();

    private final byte[] bmp;
    private final int[] starts;
    private final int[] ends;
    private final byte[] classes;

    private CharClasses(byte[] bmp, int[] starts, int[] ends, byte[] classes) {
        this.bmp = bmp;
        this.starts = starts;
        this.ends = ends;
        this.classes = classes;
    }

    static CharClasses get() {
        return INSTANCE;
    }

    /** Class of a code point. */
    byte of(int codePoint) {
        if (codePoint < 0x10000) {
            return bmp[codePoint];
        }
        int lo = 0;
        int hi = starts.length - 1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            if (codePoint < starts[mid]) {
                hi = mid - 1;
            } else if (codePoint > ends[mid]) {
                lo = mid + 1;
            } else {
                return classes[mid];
            }
        }
        return KEEP;
    }

    /** Unicode {@code White_Space}, the property behind Rust's {@code char::is_whitespace}. */
    static boolean isWhitespace(int c) {
        return (c >= 0x09 && c <= 0x0D) || c == 0x20 || c == 0x85 || c == 0xA0 || c == 0x1680
                || (c >= 0x2000 && c <= 0x200A) || c == 0x2028 || c == 0x2029 || c == 0x202F
                || c == 0x205F || c == 0x3000;
    }

    /**
     * The Chinese-character ranges of the reference {@code BertNormalizer}. They differ from the
     * original BERT list in one place: U+2B820..U+2B91F is not included.
     */
    static boolean isChinese(int c) {
        return (c >= 0x4E00 && c <= 0x9FFF) || (c >= 0x3400 && c <= 0x4DBF)
                || (c >= 0x20000 && c <= 0x2A6DF) || (c >= 0x2A700 && c <= 0x2B73F)
                || (c >= 0x2B740 && c <= 0x2B81F) || (c >= 0x2B920 && c <= 0x2CEAF)
                || (c >= 0xF900 && c <= 0xFAFF) || (c >= 0x2F800 && c <= 0x2FA1F);
    }

    private static CharClasses load() {
        byte[] bmp = new byte[0x10000];
        List<int[]> supplementary = new ArrayList<>();
        try (InputStream in = CharClasses.class.getResourceAsStream(RESOURCE)) {
            if (in == null) {
                throw new IllegalStateException("missing resource " + RESOURCE);
            }
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank() || line.startsWith("#")) {
                    continue;
                }
                String[] parts = line.trim().split("\\s+");
                if (parts.length != 3) {
                    throw new IllegalStateException("bad line in " + RESOURCE + ": " + line);
                }
                byte cls = switch (parts[0]) {
                    case "C" -> CONTROL;
                    case "M" -> MARK;
                    case "P" -> PUNCTUATION;
                    case "W" -> WHITESPACE;
                    default -> throw new IllegalStateException("unknown class in " + RESOURCE + ": " + line);
                };
                int first = Integer.parseInt(parts[1], 16);
                int last = Integer.parseInt(parts[2], 16);
                for (int c = first; c <= Math.min(last, 0xFFFF); c++) {
                    bmp[c] = cls;
                }
                if (last >= 0x10000) {
                    supplementary.add(new int[] {Math.max(first, 0x10000), last, cls});
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("cannot read " + RESOURCE, e);
        }
        supplementary.sort((a, b) -> Integer.compare(a[0], b[0]));
        int n = supplementary.size();
        int[] starts = new int[n];
        int[] ends = new int[n];
        byte[] classes = new byte[n];
        for (int i = 0; i < n; i++) {
            starts[i] = supplementary.get(i)[0];
            ends[i] = supplementary.get(i)[1];
            classes[i] = (byte) supplementary.get(i)[2];
        }
        return new CharClasses(bmp, starts, ends, classes);
    }
}
