package org.dynamisengine.literarynlp.burrtoken;

import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.dynamisengine.literarynlp.source.Book;
import org.dynamisengine.literarynlp.source.BookJson;

/**
 * Locates the local files the integration tests read in place: llama.cpp's vocabulary-only test models with their
 * reference pairs, a Llama 3.2 GGUF, and the invented dev story. A missing file skips the test with a message.
 */
final class LocalFiles {
    private static final Map<Path, BurrTokenCounter> COUNTERS = new ConcurrentHashMap<>();

    private LocalFiles() {
    }

    /**
     * A configured local file: the system property if set and non-empty, else the environment variable, else
     * null. There is no built-in default, so no machine-specific location is assumed.
     */
    static Path configured(String property, String environment) {
        String v = System.getProperty(property, "");
        if (v.isBlank() || v.startsWith("${")) {
            v = System.getenv().getOrDefault(environment, "");
        }
        return v.isBlank() ? null : Path.of(v);
    }

    /** The llama.cpp b12977 {@code models} folder, or null when not configured. */
    static Path vocabDir() {
        return configured("burrtoken.vocab.dir", "LITERARYNLP_BURRTOKEN_VOCAB_DIR");
    }

    /** {@code ggml-vocab-NAME.gguf}, or a skipped test if it is absent. */
    static Path vocab(String name) {
        Path dir = vocabDir();
        assumeTrue(dir != null, "llama.cpp test vocabularies not configured (set -Dburrtoken.vocab.dir or "
                + "LITERARYNLP_BURRTOKEN_VOCAB_DIR to llama.cpp's models folder)");
        Path p = dir.resolve("ggml-vocab-" + name + ".gguf");
        assumeTrue(Files.isRegularFile(p), "llama.cpp test vocabulary not found: ggml-vocab-" + name
                + ".gguf (set -Dburrtoken.vocab.dir to llama.cpp's models folder)");
        return p;
    }

    /** {@code ggml-vocab-NAME.gguf} with its reference pair, or a skipped test if any is absent. */
    static Path vocabWithReference(String name) {
        Path p = vocab(name);
        assumeTrue(LlamaCppReference.exists(p), "reference pair not found for ggml-vocab-" + name + ".gguf");
        return p;
    }

    /** A Llama 3.2 GGUF, or a skipped test if it is absent. */
    static Path llama32() {
        Path p = configured("burrtoken.llama32.gguf", "LITERARYNLP_BURRTOKEN_LLAMA32_GGUF");
        assumeTrue(p != null && Files.isRegularFile(p),
                "Llama 3.2 GGUF not found (set -Dburrtoken.llama32.gguf or LITERARYNLP_BURRTOKEN_LLAMA32_GGUF)");
        return p;
    }

    /** One counter per file for the whole test run; preparing a 128K vocabulary takes a moment. */
    static BurrTokenCounter counter(Path gguf) {
        return COUNTERS.computeIfAbsent(gguf, p -> {
            try {
                return BurrTokenCounter.open(p);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
    }

    /**
     * A fresh, empty folder under {@code target/test-scratch}, so tests write nothing outside the module's build
     * directory (JUnit's {@code @TempDir} would use the system temporary folder).
     */
    static Path scratchDir(String label) {
        try {
            Path base = Files.createDirectories(Path.of("target", "test-scratch"));
            return Files.createTempDirectory(base, label + "-");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The invented dev story. */
    static Book devBook() throws IOException {
        Path fixtures = Path.of(System.getProperty("literarynlp.fixtures", "../fixtures"));
        Path book = fixtures.resolve("dev/lantern-ferry.book.json");
        assumeTrue(Files.isRegularFile(book), "dev fixture not found: " + book);
        return BookJson.read(book);
    }
}
