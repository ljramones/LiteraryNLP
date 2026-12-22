package org.dynamisengine.literarynlp.comparison;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import opennlp.tools.sentdetect.SentenceDetectorME;
import opennlp.tools.sentdetect.SentenceModel;
import opennlp.tools.tokenize.TokenizerME;
import opennlp.tools.tokenize.TokenizerModel;
import opennlp.tools.util.Span;
import org.dynamisengine.literarynlp.eval.SegmentationScorer;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.source.Book;
import org.dynamisengine.literarynlp.source.Paragraph;
import org.dynamisengine.literarynlp.text.Segmenter;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Task 1: Apache OpenNLP 2.5.x sentence detector and tokenizer (UD English EWT models 1.3) against the
 * core segmenter and the regular-expression baseline, on both segmentation fixtures with the core
 * {@link SegmentationScorer}, plus sentence-boundary agreement with the core over every story paragraph
 * and timings. Skipped when the models are absent: run
 * {@code LITNLP_ALLOW_DOWNLOADS=1 scripts/setup-opennlp-models.sh}.
 */
class OpenNlpComparisonTest {
    static final String SENTENCE_MODEL = "opennlp-en-ud-ewt-sentence-1.3-2.5.4.bin";
    static final String TOKEN_MODEL = "opennlp-en-ud-ewt-tokens-1.3-2.5.4.bin";
    static final String SENTENCE_SHA256 = "4de58d12b09421003c8b1ba13e8b58ec533b28e1f22a65272119dc0993d333e8";
    static final String TOKEN_SHA256 = "95139111197ba9f1165fc12be8d4cbac05ea3912f995d167efa1a0e04e3e649a";

    private static SentenceDetectorME sentences;
    private static TokenizerME tokens;
    private static double modelLoadMs;

    @BeforeAll
    static void loadModels() throws IOException {
        Path dir = EvalSupport.openNlpModels();
        Path s = dir.resolve(SENTENCE_MODEL);
        Path t = dir.resolve(TOKEN_MODEL);
        if (!Files.isRegularFile(s) || !Files.isRegularFile(t)) {
            return;
        }
        assertEquals(SENTENCE_SHA256, EvalSupport.sha256Hex(s), "unexpected sentence model");
        assertEquals(TOKEN_SHA256, EvalSupport.sha256Hex(t), "unexpected tokenizer model");
        long t0 = System.nanoTime();
        try (InputStream in = Files.newInputStream(s); InputStream in2 = Files.newInputStream(t)) {
            sentences = new SentenceDetectorME(new SentenceModel(in));
            tokens = new TokenizerME(new TokenizerModel(in2));
        }
        modelLoadMs = (System.nanoTime() - t0) / 1e6;
    }

    @BeforeEach
    void requireModels() {
        assumeTrue(sentences != null && tokens != null,
                "OpenNLP models absent; run LITNLP_ALLOW_DOWNLOADS=1 scripts/setup-opennlp-models.sh");
    }

    /** OpenNLP's segmentation of one text, in the scorer's form. */
    static SegmentationScorer.Output openNlp(String text) {
        List<String> s = new ArrayList<>();
        for (int[] span : sentenceSpans(text)) {
            s.add(text.substring(span[0], span[1]));
        }
        return new SegmentationScorer.Output(s, Arrays.asList(tokens.tokenize(text)));
    }

    static List<int[]> sentenceSpans(String text) {
        List<int[]> raw = new ArrayList<>();
        for (Span sp : sentences.sentPosDetect(text)) {
            raw.add(new int[] {sp.getStart(), sp.getEnd()});
        }
        return EvalSupport.trim(text, raw);
    }

    @Test
    void scoresSegmentationFixturesAgainstCoreAndBaseline() {
        Map<String, Object> report = Json.obj();
        report.put("opennlpTools", opennlp.tools.util.Version.currentVersion().toString());
        report.put("sentenceModel", SENTENCE_MODEL);
        report.put("tokenModel", TOKEN_MODEL);
        report.put("modelLoadMs", Math.round(modelLoadMs * 10) / 10.0);
        Map<String, Object> sets = Json.obj();
        for (String set : EvalSupport.SETS) {
            Map<String, Object> cases = EvalSupport.segmentationCases(set);
            Map<String, Object> core = SegmentationScorer.score(cases, SegmentationScorer::library);
            Map<String, Object> baseline = SegmentationScorer.score(cases, SegmentationScorer::baseline);
            Map<String, Object> open = SegmentationScorer.score(cases, OpenNlpComparisonTest::openNlp);
            Map<String, Object> m = Json.obj();
            m.put("literarynlp", EvalSupport.summary(core));
            m.put("baseline", EvalSupport.summary(baseline));
            m.put("opennlp", EvalSupport.summary(open));
            m.put("opennlpErrors", open.get("errors"));
            sets.put(set, m);
            System.out.println("[opennlp] " + set + ": core " + EvalSupport.line(core) + "; baseline "
                    + EvalSupport.line(baseline) + "; opennlp " + EvalSupport.line(open));

            int cases1 = EvalSupport.count(core, "cases");
            assertEquals(cases1, EvalSupport.count(open, "cases"));
            // The decision (optional comparator, not adopted) rests on OpenNLP not beating the core here.
            assertTrue(EvalSupport.count(open, "casesAllSentencesRight") <= EvalSupport.count(core, "casesAllSentencesRight"),
                    set + ": OpenNLP now beats the core on whole cases; revisit docs/TOOL-DECISIONS.md");
            assertTrue(EvalSupport.count(open, "tokenCasesRight") <= EvalSupport.count(core, "tokenCasesRight"),
                    set + ": OpenNLP now beats the core on token cases; revisit docs/TOOL-DECISIONS.md");
        }
        report.put("sets", sets);
        EvalSupport.writeReport("opennlp-segmentation", report);
    }

    @Test
    void measuresStoryBoundaryAgreementAndSpeed() {
        Map<String, Object> report = Json.obj();
        List<Book> books = new ArrayList<>();
        List<String> texts = new ArrayList<>();
        int chars = 0;
        for (String set : EvalSupport.SETS) {
            Book book = EvalSupport.book(set);
            books.add(book);
            Map<String, Object> agreement = EvalSupport.agreement(book, (Paragraph p) -> sentenceSpans(p.text()));
            report.put(EvalSupport.storyPath(set), agreement);
            System.out.println("[opennlp] " + set + " story: " + agreement.get("paragraphsIdentical") + "/"
                    + agreement.get("paragraphs") + " paragraphs identical; internal boundaries agreed "
                    + agreement.get("agreedInternalBoundaries") + " (core " + agreement.get("coreInternalBoundaries")
                    + ", opennlp " + agreement.get("otherInternalBoundaries") + ")");
            for (Paragraph p : book.paragraphs()) {
                if (!p.text().isBlank()) {
                    texts.add(p.text());
                    chars += p.text().length();
                }
            }
            assertTrue((int) agreement.get("paragraphs") > 0);
        }
        double core = EvalSupport.bestMillis(200, 20, () -> {
            for (Book b : books) {
                EvalSupport.consume(Segmenter.segment(b).paragraphs().size());
            }
        });
        double open = EvalSupport.bestMillis(200, 20, () -> {
            for (String t : texts) {
                EvalSupport.consume(sentences.sentPosDetect(t).length + tokens.tokenizePos(t).length);
            }
        });
        Map<String, Object> timing = Json.obj();
        timing.put("paragraphs", texts.size());
        timing.put("utf16Chars", chars);
        timing.put("method", "best of 20 passes after 200 warm-up passes over both stories, one JVM");
        timing.put("coreSegmentMs", core);
        timing.put("opennlpSentencesPlusTokensMs", open);
        timing.put("opennlpModelLoadMs", Math.round(modelLoadMs * 10) / 10.0);
        report.put("timing", timing);
        System.out.println("[opennlp] timing over " + texts.size() + " paragraphs: core " + core + " ms (tokens, quotes, "
                + "sentences); opennlp " + open + " ms (sentences + tokens); model load " + timing.get("opennlpModelLoadMs") + " ms");
        EvalSupport.writeReport("opennlp-stories", report);
    }
}
