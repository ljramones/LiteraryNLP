package org.dynamisengine.literarynlp.onnx;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.source.Citation;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Loading, batching, truncation and determinism of the ONNX embedder. */
class MiniLmEmbedderTest {
    /** Batch-versus-single tolerance: padding is masked, so only float rounding differs. */
    static final double BATCH_MAX_ABS_DIFF = 1e-6;

    private static MiniLmEmbedder embedder;
    private static List<String> sentences;

    @BeforeAll
    static void open() throws IOException {
        embedder = MiniLmEmbedder.open(TestModel.require());
        sentences = Fixtures.sentences(Fixtures.devBook()).stream().map(Citation::text).toList();
    }

    @AfterAll
    static void close() {
        if (embedder != null) {
            embedder.close();
        }
    }

    @Test
    void loadsOnThisPlatform() {
        MiniLmEmbedder.LoadReport report = embedder.loadReport();
        assertEquals("sentence-transformers/all-MiniLM-L6-v2", report.modelId());
        assertEquals(384, embedder.dimension());
        assertEquals(128, embedder.tokenizer().maxLength());
        assertFalse(report.onnxRuntimeVersion().isBlank());
        assertTrue(report.session().toNanos() > 0);
        System.out.printf("loaded %s on %s, ONNX Runtime %s, java %s: tokenizer %d ms, runtime %d ms, session %d ms%n",
                report.modelId(), report.platform(), report.onnxRuntimeVersion(), System.getProperty("java.version"),
                report.tokenizer().toMillis(), report.runtime().toMillis(), report.session().toMillis());
        if ("aarch64".equals(System.getProperty("os.arch")) && System.getProperty("os.name").startsWith("Mac")) {
            assertEquals("Mac OS X aarch64", report.platform());
        }
    }

    @Test
    void vectorsHaveUnitLength() {
        for (float[] v : embedder.embedAll(sentences)) {
            double n = 0;
            for (float x : v) {
                n += (double) x * x;
            }
            assertEquals(1.0, Math.sqrt(n), 1e-6);
        }
    }

    @Test
    void batchingEqualsSingle() {
        List<float[]> singles = new ArrayList<>();
        for (String s : sentences) {
            singles.add(embedder.embed(s));
        }
        double worst = 0;
        for (int batchSize : new int[] {1, 7, 32, 256}) {
            try (MiniLmEmbedder batched = reopen(new MiniLmEmbedder.Options(0, batchSize))) {
                List<float[]> vectors = batched.embedAll(sentences);
                for (int i = 0; i < sentences.size(); i++) {
                    worst = Math.max(worst, maxAbsDiff(singles.get(i), vectors.get(i)));
                }
            }
        }
        Map<String, Object> report = Json.obj();
        report.put("sentences", sentences.size());
        report.put("batchSizes", List.of(1, 7, 32, 256));
        report.put("maxAbsDiffBatchVsSingle", worst);
        report.put("tolerance", BATCH_MAX_ABS_DIFF);
        Fixtures.writeReport("batch-vs-single.json", report);
        System.out.printf("batch vs single: %d sentences, max |diff| %.3g%n", sentences.size(), worst);
        assertTrue(worst <= BATCH_MAX_ABS_DIFF, "batch differs from single by " + worst);
    }

    @Test
    void repeatedRunsAreBitwiseIdentical() throws IOException {
        List<float[]> first = embedder.embedAll(sentences);
        List<float[]> second = embedder.embedAll(sentences);
        try (MiniLmEmbedder other = MiniLmEmbedder.open(TestModel.require())) {
            List<float[]> third = other.embedAll(sentences);
            for (int i = 0; i < sentences.size(); i++) {
                assertArrayEquals(first.get(i), second.get(i), sentences.get(i));
                assertArrayEquals(first.get(i), third.get(i), sentences.get(i));
            }
        }
        assertArrayEquals(embedder.embed(sentences.getFirst()), embedder.embed(sentences.getFirst()));
    }

    @Test
    void textPastTheLimitIsIgnored() {
        String paragraph = "Mara Quill reached Harrowgate on 3 March 1871, two hours after dark. The sign above the inn "
                + "read in black brushstrokes, and beneath it someone had painted a red lantern for travellers "
                + "who could not read it. ";
        String text = paragraph.repeat(4);
        Encoding full = embedder.tokenizer().encode(text);
        assertTrue(full.truncated());
        assertEquals(128, full.size());
        assertTrue(embedder.truncates(text));
        int cut = full.subwords().get(126).end();
        String prefix = text.substring(0, cut);
        assertArrayEquals(full.inputIds(), embedder.tokenizer().encode(prefix).inputIds());
        assertArrayEquals(embedder.embed(prefix), embedder.embed(text));
        assertArrayEquals(embedder.embed(text), embedder.embed(text + " And then the river rose."));
    }

    @Test
    void closedEmbedderRefusesWork() throws IOException {
        MiniLmEmbedder closing = MiniLmEmbedder.open(TestModel.require());
        closing.close();
        closing.close();
        assertThrows(IllegalStateException.class, () -> closing.embed("after close"));
    }

    @Test
    void emptyInputsAreFine() {
        assertEquals(0, embedder.embedAll(List.of()).size());
        assertEquals(384, embedder.embed("").length);
    }

    private static MiniLmEmbedder reopen(MiniLmEmbedder.Options options) {
        try {
            return MiniLmEmbedder.open(TestModel.require(), options);
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    static double maxAbsDiff(float[] a, float[] b) {
        double m = 0;
        for (int i = 0; i < a.length; i++) {
            m = Math.max(m, Math.abs(a[i] - b[i]));
        }
        return m;
    }
}
