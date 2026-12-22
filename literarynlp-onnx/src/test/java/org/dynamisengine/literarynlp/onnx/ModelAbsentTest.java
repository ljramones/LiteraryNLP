package org.dynamisengine.literarynlp.onnx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.source.Book;
import org.dynamisengine.literarynlp.source.CitationCheck;
import org.dynamisengine.literarynlp.source.Citations;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.opentest4j.TestAbortedException;

/** Everything that must work, or fail cleanly, without the model. These tests never skip. */
class ModelAbsentTest {

    @Test
    void modelTestsSkipWhenTheDirectoryIsEmpty(@TempDir Path empty) {
        assertThrows(TestAbortedException.class, () -> TestModel.require(empty));
    }

    @Test
    void openingAMissingModelFailsWithAClearError(@TempDir Path empty) {
        NoSuchFileException e = assertThrows(NoSuchFileException.class, () -> MiniLmEmbedder.open(empty));
        assertTrue(e.getMessage().contains("model.onnx"), e.getMessage());
    }

    @Test
    void theModelPathComesFromTheCaller() {
        String old = System.getProperty(MiniLmEmbedder.MODEL_PROPERTY);
        try {
            System.clearProperty(MiniLmEmbedder.MODEL_PROPERTY);
            assertTrue(MiniLmEmbedder.configuredModelDirectory().isEmpty());
            assertThrows(java.io.IOException.class, MiniLmEmbedder::openConfigured);
            System.setProperty(MiniLmEmbedder.MODEL_PROPERTY, "/models/minilm");
            assertEquals(Path.of("/models/minilm"), MiniLmEmbedder.configuredModelDirectory().orElseThrow());
        } finally {
            if (old == null) {
                System.clearProperty(MiniLmEmbedder.MODEL_PROPERTY);
            } else {
                System.setProperty(MiniLmEmbedder.MODEL_PROPERTY, old);
            }
        }
    }

    @Test
    void passageFinderRanksWithAnyEmbedder() {
        Book book = Fixtures.devBook();
        PassageFinder.Index index = new PassageFinder(new WordCountEmbedder()).index(book, PassageFinder.Unit.SENTENCE);
        List<PassageCandidate> found = index.find("Mind the third plank", 3);
        assertEquals(3, found.size());
        assertEquals("ch2.p3", found.getFirst().citation().paragraphId());
        for (int i = 0; i < found.size(); i++) {
            PassageCandidate c = found.get(i);
            assertEquals(i + 1, c.rank());
            assertTrue(c.requiresConfirmation());
            assertEquals(CitationCheck.Status.VALID, Citations.verify(book, c.citation()).status());
            assertEquals("candidate", Json.asObject(c.toJson()).get("status"));
            assertEquals(Boolean.TRUE, Json.asObject(c.toJson()).get("requiresConfirmation"));
        }
        assertEquals(index.passages().size(), index.find("anything at all", 10_000).size());
        assertThrows(IllegalArgumentException.class, () -> index.find("x", 0));
    }

    @Test
    void repeatedWordingIsNeverResolvedToOnePassage() {
        Book book = Fixtures.devBook();
        List<PassageCandidate> found = new PassageFinder(new WordCountEmbedder())
                .find(book, "the river keeps what it takes", 2);
        assertEquals(java.util.Set.of("ch1.p8", "ch4.p3"),
                java.util.Set.copyOf(found.stream().map(c -> c.citation().paragraphId()).toList()));
        assertTrue(found.stream().allMatch(PassageCandidate::requiresConfirmation));

        String line = "The lamp burned low.";
        Book twice = new Book("twice", "", List.of(new org.dynamisengine.literarynlp.source.Chapter("c", "", List.of(
                new org.dynamisengine.literarynlp.source.Paragraph("p1", "Rain fell on the mill road."),
                new org.dynamisengine.literarynlp.source.Paragraph("p2", line),
                new org.dynamisengine.literarynlp.source.Paragraph("p3", "Nobody spoke."),
                new org.dynamisengine.literarynlp.source.Paragraph("p4", line)))));
        List<PassageCandidate> tie = new PassageFinder(new WordCountEmbedder()).find(twice, "the lamp burned low", 4);
        assertEquals(List.of("p2", "p4"), tie.subList(0, 2).stream().map(c -> c.citation().paragraphId()).toList());
        assertEquals(tie.get(0).score(), tie.get(1).score(), 0.0, "identical text, identical score");
        assertTrue(tie.stream().allMatch(PassageCandidate::requiresConfirmation));
    }

    @Test
    void paragraphUnitCitesWholeParagraphs() {
        Book book = Fixtures.devBook();
        PassageFinder.Index index = new PassageFinder(new WordCountEmbedder()).index(book, PassageFinder.Unit.PARAGRAPH);
        assertEquals(35, index.passages().size());
        PassageCandidate top = index.find("Kenji wrote the date in the ledger", 1).getFirst();
        assertEquals("ch4.p8", top.citation().paragraphId());
        assertEquals(book.paragraph("ch4.p8").orElseThrow().text(), top.citation().text());
        assertEquals(PassageFinder.Unit.PARAGRAPH, top.unit());
    }

    /** A model-free bag-of-words embedder: hashed lowercase word counts, normalised. */
    static final class WordCountEmbedder implements TextEmbedder {
        private static final Pattern WORD = Pattern.compile("\\p{L}+");

        @Override
        public int dimension() {
            return 512;
        }

        @Override
        public List<float[]> embedAll(List<String> texts) {
            List<float[]> out = new ArrayList<>();
            for (String text : texts) {
                float[] v = new float[dimension()];
                Matcher m = WORD.matcher(text.toLowerCase(Locale.ROOT));
                while (m.find()) {
                    v[Math.floorMod(m.group().hashCode(), dimension())] += 1;
                }
                double n = 0;
                for (float x : v) {
                    n += x * x;
                }
                for (int i = 0; i < v.length && n > 0; i++) {
                    v[i] /= (float) Math.sqrt(n);
                }
                out.add(v);
            }
            return out;
        }

        @Override
        public String modelId() {
            return "word-count";
        }
    }

    @Test
    void wordCountEmbedderIsSane() {
        float[] v = new WordCountEmbedder().embed("a b");
        double n = 0;
        for (float x : v) {
            n += x * x;
        }
        assertEquals(1.0, n, 1e-6);
    }
}
