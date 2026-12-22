package org.dynamisengine.literarynlp.burrtoken;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Reads llama.cpp's tokenizer reference pairs, {@code ggml-vocab-NAME.gguf.inp} and {@code .gguf.out}, exactly as
 * llama.cpp's {@code tests/test-tokenizer-0.cpp} reads them.
 *
 * <p>The {@code .inp} file holds the test texts, each followed by the separator line {@code __ggml_vocab_test__}
 * (the separator is {@code "\n__ggml_vocab_test__\n"}; a text after the last separator, if any, is a test too). The
 * {@code .out} file holds one line per text: the expected ids separated by single spaces, with leading and trailing
 * white space ignored, and an empty line for an empty result. llama.cpp's {@code convert_hf_to_gguf_update.py}
 * writes both, taking the ids from Hugging Face {@code tokenizer.encode(text, add_special_tokens=False)}; the
 * llama.cpp test then tokenizes with {@code add_special = false, parse_special = false}.
 */
public final class LlamaCppReference {
    /** The separator between test texts in an {@code .inp} file. */
    public static final String SEPARATOR = "\n__ggml_vocab_test__\n";

    private LlamaCppReference() {
    }

    /** The {@code .inp} file next to a vocabulary file. */
    public static Path inputFile(Path gguf) {
        return gguf.resolveSibling(gguf.getFileName() + ".inp");
    }

    /** The {@code .out} file next to a vocabulary file. */
    public static Path outputFile(Path gguf) {
        return gguf.resolveSibling(gguf.getFileName() + ".out");
    }

    /** Whether both reference files exist next to a vocabulary file. */
    public static boolean exists(Path gguf) {
        return Files.isRegularFile(inputFile(gguf)) && Files.isRegularFile(outputFile(gguf));
    }

    /**
     * Reads the reference pair next to a vocabulary file, in file order.
     *
     * @throws IOException if either file is missing, is not UTF-8, or the two disagree on the number of tests
     */
    public static List<ReferenceCase> read(Path gguf) throws IOException {
        String input = strictUtf8(Files.readAllBytes(inputFile(gguf)), inputFile(gguf));
        String output = strictUtf8(Files.readAllBytes(outputFile(gguf)), outputFile(gguf));
        List<String> texts = splitInputs(input);
        List<String> lines = lines(output);
        if (texts.size() != lines.size()) {
            throw new IOException(inputFile(gguf).getFileName() + " has " + texts.size() + " tests but "
                    + outputFile(gguf).getFileName() + " has " + lines.size() + " lines");
        }
        List<ReferenceCase> cases = new ArrayList<>(texts.size());
        for (int i = 0; i < texts.size(); i++) {
            cases.add(new ReferenceCase(i, texts.get(i), parseIds(lines.get(i), i)));
        }
        return List.copyOf(cases);
    }

    /** Splits an {@code .inp} file as test-tokenizer-0 does. */
    static List<String> splitInputs(String raw) {
        List<String> out = new ArrayList<>();
        int pos = 0;
        while (pos < raw.length()) {
            int next = raw.indexOf(SEPARATOR, pos);
            if (next < 0) {
                out.add(raw.substring(pos));
                break;
            }
            out.add(raw.substring(pos, next));
            pos = next + SEPARATOR.length();
        }
        return out;
    }

    /** Lines as std::getline gives them: a final line without a newline counts, a trailing newline adds none. */
    static List<String> lines(String raw) {
        List<String> out = new ArrayList<>();
        int pos = 0;
        while (pos < raw.length()) {
            int next = raw.indexOf('\n', pos);
            if (next < 0) {
                out.add(raw.substring(pos));
                break;
            }
            out.add(raw.substring(pos, next));
            pos = next + 1;
        }
        return out;
    }

    private static List<Integer> parseIds(String line, int index) throws IOException {
        String trimmed = line.strip();
        if (trimmed.isEmpty()) {
            return List.of();
        }
        List<Integer> ids = new ArrayList<>();
        for (String part : trimmed.split(" ", -1)) {
            try {
                ids.add(Integer.parseInt(part));
            } catch (NumberFormatException e) {
                throw new IOException("reference line " + index + " holds a non-integer token id");
            }
        }
        return ids;
    }

    private static String strictUtf8(byte[] bytes, Path file) throws IOException {
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException e) {
            throw new IOException(file.getFileName() + " is not well-formed UTF-8", e);
        }
    }
}
