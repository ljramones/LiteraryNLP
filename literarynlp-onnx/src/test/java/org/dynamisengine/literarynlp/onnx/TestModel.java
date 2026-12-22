package org.dynamisengine.literarynlp.onnx;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Assumptions;

/** Locates the local model for tests and skips cleanly when it is absent. */
final class TestModel {
    /** Conventional fallback: where the Chroma library caches this sentence-transformers export. */
    static final Path DEFAULT_DIRECTORY = Path.of(System.getProperty("user.home"), ".cache", "chroma", "onnx_models",
            "all-MiniLM-L6-v2", "onnx");

    private static WordPieceTokenizer tokenizer;

    private TestModel() {
    }

    /** {@code -Dliterarynlp.onnx.model}, else {@code LITERARYNLP_ONNX_MODEL_DIR}, else the Chroma cache. */
    static Path directory() {
        return MiniLmEmbedder.configuredModelDirectory().orElse(DEFAULT_DIRECTORY);
    }

    /** The model directory, or a skipped test when it lacks the model files. */
    static Path require() {
        return require(directory());
    }

    /** The given directory, or a skipped test when it lacks the model files. */
    static Path require(Path dir) {
        Assumptions.assumeTrue(Files.isRegularFile(dir.resolve("model.onnx"))
                        && Files.isRegularFile(dir.resolve("tokenizer.json"))
                        && Files.isRegularFile(dir.resolve("vocab.txt")),
                () -> "all-MiniLM-L6-v2 export not found in " + dir + "; set -D" + MiniLmEmbedder.MODEL_PROPERTY);
        return dir;
    }

    /** The tokenizer from the model's tokenizer.json, shared within a JVM. */
    static synchronized WordPieceTokenizer tokenizer() {
        Path dir = require();
        if (tokenizer == null) {
            try {
                tokenizer = WordPieceTokenizer.fromTokenizerJson(dir.resolve("tokenizer.json"));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        return tokenizer;
    }
}
