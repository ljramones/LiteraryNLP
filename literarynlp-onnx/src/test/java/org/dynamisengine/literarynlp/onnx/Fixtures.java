package org.dynamisengine.literarynlp.onnx;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.source.Book;
import org.dynamisengine.literarynlp.source.BookJson;
import org.dynamisengine.literarynlp.source.Citation;
import org.dynamisengine.literarynlp.source.Citations;
import org.dynamisengine.literarynlp.text.SegmentedParagraph;
import org.dynamisengine.literarynlp.text.Segmenter;
import org.dynamisengine.literarynlp.text.Sentence;

/** Fixture books, the parity reference and the report directory. */
final class Fixtures {
    private Fixtures() {
    }

    /** The invented dev story. */
    static Book devBook() {
        try {
            return BookJson.read(Path.of(System.getProperty("literarynlp.fixtures", "../fixtures"),
                    "dev", "lantern-ferry.book.json"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Every sentence of a book as a citation, in reading order. */
    static List<Citation> sentences(Book book) {
        List<Citation> out = new ArrayList<>();
        for (SegmentedParagraph p : Segmenter.segment(book).paragraphs()) {
            for (Sentence s : p.sentences()) {
                if (s.end() > s.start()) {
                    out.add(Citations.of(book, p.paragraphId(), s.start(), s.end()));
                }
            }
        }
        return out;
    }

    /** The parity reference written by scripts/setup-onnx-parity.sh. */
    static Map<String, Object> reference() {
        try (var in = Fixtures.class.getResourceAsStream("/parity/minilm-reference.json")) {
            if (in == null) {
                throw new IllegalStateException("missing parity/minilm-reference.json");
            }
            return Json.parseObject(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Writes a JSON report under target/onnx-reports. */
    static Path writeReport(String name, Object json) {
        Path dir = Path.of(System.getProperty("literarynlp.onnx.reportDir", "target/onnx-reports"));
        try {
            Files.createDirectories(dir);
            Path file = dir.resolve(name);
            Files.writeString(file, Json.writePretty(json) + "\n");
            return file;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
