package org.dynamisengine.literarynlp.eval;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.text.BaselineSegmenter;
import org.dynamisengine.literarynlp.text.SegmentedParagraph;
import org.dynamisengine.literarynlp.text.Segmenter;
import org.dynamisengine.literarynlp.text.Sentence;
import org.dynamisengine.literarynlp.text.Token;

/**
 * Scores sentence and token boundaries against labelled cases, for the library's segmenter and for
 * the regular-expression baseline. Each case counts as right only if every boundary is right.
 */
public final class SegmentationScorer {
    private SegmentationScorer() {
    }

    /** Sentences and tokens produced by a segmenter for one text. */
    public record Output(List<String> sentences, List<String> tokens) {
    }

    /** Scores the library segmenter and the baseline. */
    public static Map<String, Object> score(Map<String, Object> cases) {
        Map<String, Object> m = Json.obj();
        m.put("literarynlp", score(cases, SegmentationScorer::library));
        m.put("baseline", score(cases, SegmentationScorer::baseline));
        return m;
    }

    /** Scores one segmenter. */
    public static Map<String, Object> score(Map<String, Object> cases, Function<String, Output> segmenter) {
        int sentencesRight = 0;
        int cases1 = 0;
        int tokensRight = 0;
        int tokenCases = 0;
        int boundariesGold = 0;
        int boundariesRight = 0;
        int boundariesSystem = 0;
        List<String> errors = new ArrayList<>();
        for (Map<String, Object> c : Json.objects(cases, "cases")) {
            String text = Json.str(c, "text");
            Output out = segmenter.apply(text);
            List<String> want = Json.strings(c, "sentences");
            cases1++;
            List<Integer> wb = ends(text, want);
            List<Integer> gb = ends(text, out.sentences());
            boundariesGold += wb.size();
            boundariesSystem += gb.size();
            for (Integer b : gb) {
                if (wb.contains(b)) {
                    boundariesRight++;
                }
            }
            if (out.sentences().equals(want)) {
                sentencesRight++;
            } else {
                errors.add(Json.str(c, "id") + " sentences: expected " + want + ", got " + out.sentences());
            }
            List<String> wt = Json.strings(c, "tokens");
            if (!wt.isEmpty()) {
                tokenCases++;
                if (out.tokens().equals(wt)) {
                    tokensRight++;
                } else {
                    errors.add(Json.str(c, "id") + " tokens: expected " + wt + ", got " + out.tokens());
                }
            }
        }
        Map<String, Object> m = Json.obj();
        m.put("cases", cases1);
        m.put("casesAllSentencesRight", sentencesRight);
        m.put("goldBoundaries", boundariesGold);
        m.put("systemBoundaries", boundariesSystem);
        m.put("boundariesRight", boundariesRight);
        m.put("tokenCases", tokenCases);
        m.put("tokenCasesRight", tokensRight);
        m.put("errors", errors);
        return m;
    }

    private static List<Integer> ends(String text, List<String> sentences) {
        List<Integer> out = new ArrayList<>();
        int from = 0;
        for (String s : sentences) {
            int at = text.indexOf(s, from);
            if (at < 0) {
                continue;
            }
            from = at + s.length();
            out.add(from);
        }
        return out;
    }

    /** The library segmenter. */
    public static Output library(String text) {
        SegmentedParagraph p = Segmenter.segmentText(text);
        List<String> s = new ArrayList<>();
        for (Sentence x : p.sentences()) {
            s.add(text.substring(x.start(), x.end()));
        }
        List<String> t = new ArrayList<>();
        for (Token x : p.tokens()) {
            t.add(x.text());
        }
        return new Output(s, t);
    }

    /** The regular-expression baseline. */
    public static Output baseline(String text) {
        List<String> s = new ArrayList<>();
        for (int[] span : BaselineSegmenter.sentences(text)) {
            s.add(text.substring(span[0], span[1]));
        }
        return new Output(s, BaselineSegmenter.tokens(text));
    }
}
