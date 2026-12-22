package org.dynamisengine.literarynlp.onnx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.dynamisengine.literarynlp.json.Json;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Pooled embeddings agree with Python onnxruntime on the same model.
 *
 * <p>Tolerances: each component may differ by at most {@value #MAX_ABS_DIFF} and every pair must
 * have cosine at least {@code 1 - }{@value #MAX_COSINE_GAP}. Both sides run ONNX Runtime 1.32.0 on
 * the CPU with the same graph, so the hidden states differ only by kernel scheduling; the remaining
 * error is float32 rounding (a component of a unit 384-vector is about 0.05, float32 resolves it to
 * about 4e-9) accumulated over six layers, plus the reference's nine significant digits. Python's
 * own padded-batch versus single-text difference on these inputs is about 2e-7 (recorded in the
 * reference), so 1e-5 leaves a fifty-fold margin over that noise floor while still catching any
 * real defect: a wrong pooling, mask, token or normalisation moves components by 1e-3 or more and
 * cosine by far more than 1e-6.
 */
class EmbeddingParityTest {
    static final double MAX_ABS_DIFF = 1e-5;
    static final double MAX_COSINE_GAP = 1e-6;

    private static final Map<String, Object> REFERENCE = Fixtures.reference();
    private static final List<ReferenceInput> INPUTS = ReferenceInput.all(REFERENCE);
    private static MiniLmEmbedder embedder;

    @BeforeAll
    static void open() throws IOException {
        embedder = MiniLmEmbedder.open(TestModel.require());
    }

    @AfterAll
    static void close() {
        if (embedder != null) {
            embedder.close();
        }
    }

    @Test
    void singleTextEmbeddingsMatchPython() {
        List<float[]> vectors = new ArrayList<>();
        for (ReferenceInput input : INPUTS) {
            vectors.add(embedder.embed(input.text()));
        }
        check("single", vectors);
    }

    @Test
    void batchedEmbeddingsMatchPython() {
        List<String> texts = INPUTS.stream().map(ReferenceInput::text).toList();
        check("batched", embedder.embedAll(texts));
    }

    private static void check(String mode, List<float[]> vectors) {
        double worstAbs = 0;
        double worstCosine = 1;
        String worstAbsId = "";
        String worstCosineId = "";
        double sumAbs = 0;
        for (int i = 0; i < INPUTS.size(); i++) {
            ReferenceInput input = INPUTS.get(i);
            float[] v = vectors.get(i);
            assertEquals(input.embedding().length, v.length, input.id());
            double maxAbs = 0;
            double dot = 0;
            double nv = 0;
            double nr = 0;
            for (int d = 0; d < v.length; d++) {
                double r = input.embedding()[d];
                maxAbs = Math.max(maxAbs, Math.abs(v[d] - r));
                dot += v[d] * r;
                nv += (double) v[d] * v[d];
                nr += r * r;
            }
            double cosine = dot / Math.sqrt(nv * nr);
            sumAbs += maxAbs;
            if (maxAbs > worstAbs) {
                worstAbs = maxAbs;
                worstAbsId = input.id();
            }
            if (cosine < worstCosine) {
                worstCosine = cosine;
                worstCosineId = input.id();
            }
        }
        Map<String, Object> report = Json.obj();
        report.put("mode", mode);
        report.put("inputs", INPUTS.size());
        report.put("maxAbsDiff", worstAbs);
        report.put("maxAbsDiffInput", worstAbsId);
        report.put("meanOfPerInputMaxAbsDiff", sumAbs / INPUTS.size());
        report.put("minCosine", worstCosine);
        report.put("minCosineInput", worstCosineId);
        report.put("toleranceMaxAbsDiff", MAX_ABS_DIFF);
        report.put("toleranceMinCosine", 1 - MAX_COSINE_GAP);
        report.put("onnxRuntime", embedder.loadReport().onnxRuntimeVersion());
        Fixtures.writeReport("embedding-parity-" + mode + ".json", report);
        System.out.printf("embedding parity (%s): %d inputs, max |diff| %.3g (%s), min cosine %.12f (%s)%n",
                mode, INPUTS.size(), worstAbs, worstAbsId, worstCosine, worstCosineId);
        assertTrue(worstAbs <= MAX_ABS_DIFF, mode + " max abs diff " + worstAbs + " at " + worstAbsId);
        assertTrue(worstCosine >= 1 - MAX_COSINE_GAP, mode + " min cosine " + worstCosine + " at " + worstCosineId);
    }
}
