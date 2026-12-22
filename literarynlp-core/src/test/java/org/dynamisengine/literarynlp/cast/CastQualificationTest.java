package org.dynamisengine.literarynlp.cast;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.dynamisengine.literarynlp.Fixtures;
import org.dynamisengine.literarynlp.analysis.Analysis;
import org.dynamisengine.literarynlp.analysis.Analyzer;
import org.dynamisengine.literarynlp.eval.CastScorer;
import org.dynamisengine.literarynlp.eval.SegmentationScorer;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.source.Book;
import org.dynamisengine.literarynlp.source.Chapter;
import org.dynamisengine.literarynlp.source.Paragraph;
import org.junit.jupiter.api.Test;

/**
 * Dev-story qualification of cast and dialogue: zero wrong-character links in cautious mode, the
 * BookNLP-derived name clustering shown against the cautious linker and the nearest-name baseline.
 */
class CastQualificationTest {

    @SuppressWarnings("unchecked")
    private static Map<String, Object> section(Map<String, Object> m, String key) {
        return (Map<String, Object>) m.get(key);
    }

    @Test
    void cautiousModeLinksNoMentionToTheWrongCharacterAndAbstainsWhereTheTextIsOpen() {
        Book book = Fixtures.devBook();
        Analysis a = Analyzer.analyze(book);
        Map<String, Object> score = CastScorer.score(book, a.cast(), Fixtures.devLabels(),
                NearestNameBaseline.attribute(a.cast(), a.segmented()));
        Map<String, Object> mentions = section(score, "mentions");
        assertEquals(0, ((Number) mentions.get("linkedToWrongCharacter")).intValue());
        assertEquals(mentions.get("ambiguous"), mentions.get("ambiguousIncludingTruth"));
        Map<String, Object> speakers = section(score, "speakers");
        assertEquals(0, ((Number) speakers.get("wrong")).intValue());
        assertEquals(1, ((Number) speakers.get("goldUnknownAbstained")).intValue(), "“Not tonight” stays unattributed");
        assertTrue(((Number) speakers.get("correct")).intValue() >= 22);
        Map<String, Object> baseline = section(score, "speakersBaseline");
        assertTrue(((Number) baseline.get("wrong")).intValue() > 0, "the nearest-name baseline attributes wrongly");
        assertEquals(1, ((Number) baseline.get("goldUnknownAttributed")).intValue(), "the baseline never abstains");
    }

    @Test
    void bookNlpFaithfulModeMergesSharedNamesThatCautiousModeKeepsApart() {
        Book book = Fixtures.devBook();
        Analysis faithful = Analyzer.analyze(book, CastAnalyzer.Mode.BOOKNLP_FAITHFUL, null);
        Map<String, Object> score = CastScorer.score(book, faithful.cast(), Fixtures.devLabels(), null);
        assertTrue(((Number) section(score, "mentions").get("linkedToWrongCharacter")).intValue() > 0,
                "whole-book name clustering merges the two Kenjis");
        Analysis cautious = Analyzer.analyze(book);
        String innkeeper = "e:ch1.p2:0-10";
        String boy = "e:ch1.p9:6-11";
        assertTrue(cautious.cast().entity(innkeeper).isPresent() && cautious.cast().entity(boy).isPresent());
    }

    @Test
    void nameClustererPortFollowsBookNlpRules() {
        Book book = new Book("n", "n", List.of(new Chapter("c1", "", List.of(new Paragraph("p1",
                "Mr. Tomas Hale met Arthur Hale. Tomas laughed. Mr. Hale frowned. Arthur left.")))));
        Analysis a = Analyzer.analyze(book, CastAnalyzer.Mode.BOOKNLP_FAITHFUL, null);
        List<Mention> names = new ArrayList<>();
        for (Mention m : a.cast().mentions()) {
            if (m.type() == Mention.Type.PROPER) {
                names.add(m);
            }
        }
        Map<String, Integer> clusters = BookNlpNameClusterer.cluster(names);
        Map<String, Integer> byText = new HashMap<>();
        for (Mention m : names) {
            byText.putIfAbsent(m.text(), clusters.get(m.id()));
        }
        assertEquals(byText.get("Mr. Tomas Hale"), byText.get("Tomas"));
        assertEquals(byText.get("Arthur Hale"), byText.get("Arthur"));
        assertNotEquals(byText.get("Mr. Tomas Hale"), byText.get("Arthur Hale"));
    }

    @Test
    void analysisIsDeterministic() {
        Book book = Fixtures.devBook();
        String first = Json.write(Analyzer.analyze(book).toJson());
        Analyzer.analyze(Fixtures.devBook().prefix(2));
        String second = Json.write(Analyzer.analyze(book).toJson());
        assertEquals(first, second);
    }

    @Test
    @SuppressWarnings("unchecked")
    void segmentationBeatsTheBaselineOnTheDevCases() {
        Map<String, Object> s = SegmentationScorer.score(Fixtures.json("segmentation/dev.json"));
        Map<String, Object> lib = (Map<String, Object>) s.get("literarynlp");
        Map<String, Object> base = (Map<String, Object>) s.get("baseline");
        assertEquals(lib.get("cases"), lib.get("casesAllSentencesRight"));
        assertTrue(((Number) base.get("casesAllSentencesRight")).intValue() < ((Number) lib.get("cases")).intValue());
    }
}
