package org.dynamisengine.literarynlp.comparison;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.dynamisengine.literarynlp.eval.SegmentationScorer;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.source.Book;
import org.dynamisengine.literarynlp.text.Segmenter;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Task 2: spaCy 3.7 with en_core_web_sm, through outputs recorded offline by
 * {@code scripts/eval-spacy/run.sh} into {@code src/test/resources/spacy/spacy-segmentation.json} (derived
 * from invented fixture text only). The recorded sentences and tokens are scored with the same core
 * {@link SegmentationScorer} as the core and the baseline, for two spaCy configurations (dependency
 * parser, and the statistical sentence recogniser), and the recorded story spans are compared with the
 * core's sentence boundaries. The test fails if the fixtures changed after the outputs were recorded.
 */
class SpacyComparisonTest {
    private static final String RESOURCE = "/spacy/spacy-segmentation.json";
    private static Map<String, Object> recorded;

    @BeforeAll
    static void load() throws IOException {
        try (InputStream in = SpacyComparisonTest.class.getResourceAsStream(RESOURCE)) {
            assertNotNull(in, RESOURCE + " missing; run scripts/eval-spacy/run.sh");
            recorded = Json.parseObject(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    @Test
    void recordedOutputsMatchTheCurrentFixtures() {
        Map<String, Object> inputs = Json.object(recorded, "inputs");
        assertEquals(4, inputs.size());
        for (Map.Entry<String, Object> e : inputs.entrySet()) {
            assertEquals(e.getValue(), EvalSupport.sha256Hex(EvalSupport.root().resolve(e.getKey())),
                    e.getKey() + " changed since the spaCy outputs were recorded; re-run scripts/eval-spacy/run.sh");
        }
        assertEquals("3.7.5", Json.str(recorded, "spacy"));
        assertEquals("3.7.1", Json.str(recorded, "modelVersion"));
        assertEquals("MIT", Json.str(recorded, "modelLicense"));
    }

    @Test
    void scoresRecordedSpacySegmentation() {
        Map<String, Object> report = Json.obj();
        report.put("spacy", Json.str(recorded, "spacy"));
        report.put("model", Json.str(recorded, "model") + " " + Json.str(recorded, "modelVersion"));
        report.put("modelLicense", Json.str(recorded, "modelLicense"));
        report.put("modelSources", Json.strings(recorded, "modelSources"));
        Map<String, Object> configs = Json.object(recorded, "configs");
        assertTrue(Json.bool(Json.object(configs, "parser"), "identicalToFullPipeline", false),
                "the reduced parser pipeline must reproduce the full default pipeline");
        Map<String, Object> sets = Json.obj();
        for (String set : EvalSupport.SETS) {
            Map<String, Object> cases = EvalSupport.segmentationCases(set);
            Map<String, Object> core = SegmentationScorer.score(cases, SegmentationScorer::library);
            Map<String, Object> m = Json.obj();
            m.put("literarynlp", EvalSupport.summary(core));
            m.put("baseline", EvalSupport.summary(SegmentationScorer.score(cases, SegmentationScorer::baseline)));
            for (String name : List.of("parser", "senter")) {
                Map<String, SegmentationScorer.Output> byText = outputs(cases,
                        Json.objects(Json.object(Json.object(configs, name), "segmentation"), set));
                Map<String, Object> score = SegmentationScorer.score(cases, byText::get);
                m.put("spacy-" + name, EvalSupport.summary(score));
                m.put("spacy-" + name + "Errors", score.get("errors"));
                System.out.println("[spacy] " + set + " " + name + ": " + EvalSupport.line(score) + " (core "
                        + EvalSupport.line(core) + ")");
                assertTrue(EvalSupport.count(score, "casesAllSentencesRight") <= EvalSupport.count(core, "casesAllSentencesRight"),
                        set + ": spaCy " + name + " now beats the core on whole cases; revisit docs/TOOL-DECISIONS.md");
            }
            sets.put(set, m);
        }
        report.put("sets", sets);
        EvalSupport.writeReport("spacy-segmentation", report);
    }

    @Test
    void comparesRecordedStorySpansWithTheCore() {
        Map<String, Object> report = Json.obj();
        Map<String, Object> configs = Json.object(recorded, "configs");
        List<Book> books = new ArrayList<>();
        for (String name : List.of("parser", "senter")) {
            Map<String, Object> config = Json.object(configs, name);
            Map<String, Object> m = Json.obj();
            for (String set : EvalSupport.SETS) {
                Book book = EvalSupport.book(set);
                if (books.size() < EvalSupport.SETS.size()) {
                    books.add(book);
                }
                Map<String, List<int[]>> spans = new HashMap<>();
                for (Map<String, Object> row : Json.objects(Json.object(config, "stories"), EvalSupport.storyPath(set))) {
                    List<int[]> s = new ArrayList<>();
                    for (Object o : (List<?>) row.get("sentences")) {
                        List<?> pair = (List<?>) o;
                        s.add(new int[] {((Number) pair.get(0)).intValue(), ((Number) pair.get(1)).intValue()});
                    }
                    spans.put(Json.str(row, "p"), s);
                }
                Map<String, Object> agreement = EvalSupport.agreement(book, p -> {
                    List<int[]> s = spans.get(p.id());
                    assertNotNull(s, "no recorded spaCy output for " + p.id());
                    return s;
                });
                m.put(EvalSupport.storyPath(set), agreement);
                System.out.println("[spacy] " + set + " story " + name + ": " + agreement.get("paragraphsIdentical") + "/"
                        + agreement.get("paragraphs") + " paragraphs identical; internal boundaries agreed "
                        + agreement.get("agreedInternalBoundaries") + " (core " + agreement.get("coreInternalBoundaries")
                        + ", spacy " + agreement.get("otherInternalBoundaries") + ")");
            }
            m.put("recordedTiming", Json.object(config, "timing"));
            report.put(name, m);
        }
        double core = EvalSupport.bestMillis(200, 20, () -> {
            for (Book b : books) {
                EvalSupport.consume(Segmenter.segment(b).paragraphs().size());
            }
        });
        report.put("coreSegmentMsSameParagraphs", core);
        report.put("timingNote", "spaCy timings are recorded by the Python script (best of 5 warm passes, CPython "
                + Json.str(recorded, "python") + "); the core timing is best of 20 warm passes in this JVM");
        EvalSupport.writeReport("spacy-stories", report);
    }

    private static Map<String, SegmentationScorer.Output> outputs(Map<String, Object> cases, List<Map<String, Object>> rows) {
        Map<String, Map<String, Object>> byId = new HashMap<>();
        for (Map<String, Object> r : rows) {
            byId.put(Json.str(r, "id"), r);
        }
        Map<String, SegmentationScorer.Output> byText = new HashMap<>();
        for (Map<String, Object> c : Json.objects(cases, "cases")) {
            Map<String, Object> r = byId.get(Json.str(c, "id"));
            assertNotNull(r, "no recorded spaCy output for case " + Json.str(c, "id"));
            byText.put(Json.str(c, "text"), new SegmentationScorer.Output(Json.strings(r, "sentences"), Json.strings(r, "tokens")));
        }
        return byText;
    }
}
