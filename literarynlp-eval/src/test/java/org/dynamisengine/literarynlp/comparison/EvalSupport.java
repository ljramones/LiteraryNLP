package org.dynamisengine.literarynlp.comparison;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.dynamisengine.literarynlp.editorial.Setting;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.source.Book;
import org.dynamisengine.literarynlp.source.BookJson;
import org.dynamisengine.literarynlp.source.Digests;
import org.dynamisengine.literarynlp.source.Paragraph;
import org.dynamisengine.literarynlp.text.SegmentedParagraph;
import org.dynamisengine.literarynlp.text.Segmenter;
import org.dynamisengine.literarynlp.text.Sentence;

/**
 * Shared plumbing for the comparison tests: fixture locations (passed in by Surefire), story loading,
 * the sentence-boundary agreement measure and report writing. Reports go to
 * {@code literarynlp-eval/target/eval-reports/<name>.json} and to standard output; they never contain
 * absolute paths.
 */
public final class EvalSupport {
    /** The two labelled sets, in reporting order. */
    public static final List<String> SETS = List.of("dev", "confirmation");

    private static volatile long sink;

    private EvalSupport() {
    }

    /** Repository root ({@code literarynlp.root}, default {@code ..}). */
    public static Path root() {
        return Path.of(System.getProperty("literarynlp.root", "..")).toAbsolutePath().normalize();
    }

    /** Fixture directory. */
    public static Path fixtures() {
        return Path.of(System.getProperty("literarynlp.fixtures", root().resolve("fixtures").toString()))
                .toAbsolutePath().normalize();
    }

    /** Directory the OpenNLP setup script fills. */
    public static Path openNlpModels() {
        return Path.of(System.getProperty("literarynlp.opennlpModels", root().resolve(".work/opennlp-models").toString()))
                .toAbsolutePath().normalize();
    }

    /** Directory holding the read-only peer clones (opennlp, languagetool, CoreNLP, ...). */
    public static java.util.Optional<Path> corenlpClone() {
        // LIT-002A: an explicit location, never a fixed position relative to this checkout.
        String p = System.getProperty("literarynlp.corenlp", "");
        if (p.isBlank()) {
            p = System.getenv().getOrDefault("LITERARYNLP_CORENLP", "");
        }
        return p.isBlank() ? java.util.Optional.empty() : java.util.Optional.of(Path.of(p).toAbsolutePath().normalize());
    }

    /** Segmentation cases of a set ("dev" or "confirmation"). */
    public static Map<String, Object> segmentationCases(String set) {
        return Json.parseObject(read(fixtures().resolve("segmentation").resolve(set + ".json")));
    }

    /** Fixture-relative path of the story book of a set. */
    public static String storyPath(String set) {
        return switch (set) {
            case "dev" -> "dev/lantern-ferry";
            case "confirmation" -> "confirmation/salt-clerk";
            default -> throw new IllegalArgumentException(set);
        };
    }

    /** The story book of a set. */
    public static Book book(String set) {
        try {
            return BookJson.read(fixtures().resolve(storyPath(set) + ".book.json"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The story bible of a set. */
    public static Setting setting(String set) {
        try {
            return Setting.read(fixtures().resolve(storyPath(set) + ".setting.json"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The labels of a set's story. */
    public static Map<String, Object> labels(String set) {
        return Json.parseObject(read(fixtures().resolve(storyPath(set) + ".labels.json")));
    }

    /** Strict UTF-8 file text. */
    public static String read(Path path) {
        try {
            return BookJson.readStrictUtf8(path);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Hex SHA-256 of a file's bytes. */
    public static String sha256Hex(Path path) {
        try {
            return Digests.sha256(Files.readAllBytes(path)).replace("sha256:", "");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Sentence spans (UTF-16, half-open) the core segmenter gives every paragraph of a book, keyed by paragraph id. */
    public static Map<String, List<int[]>> coreSentenceSpans(Book book) {
        Map<String, List<int[]>> out = new LinkedHashMap<>();
        for (SegmentedParagraph p : Segmenter.segment(book).paragraphs()) {
            List<int[]> spans = new ArrayList<>();
            for (Sentence s : p.sentences()) {
                spans.add(new int[] {s.start(), s.end()});
            }
            out.put(p.paragraphId(), spans);
        }
        return out;
    }

    /** Removes surrounding whitespace from each span and drops empty ones (LiteraryNLP sentences never include it). */
    public static List<int[]> trim(String text, List<int[]> spans) {
        List<int[]> out = new ArrayList<>();
        for (int[] s : spans) {
            int a = s[0];
            int b = s[1];
            while (a < b && Character.isWhitespace(text.charAt(a))) {
                a++;
            }
            while (b > a && Character.isWhitespace(text.charAt(b - 1))) {
                b--;
            }
            if (a < b) {
                out.add(new int[] {a, b});
            }
        }
        return out;
    }

    /**
     * Sentence-boundary agreement between the core segmenter and another one over every non-empty paragraph
     * of a book. A boundary is the end of a sentence that is not the last of its paragraph; the paragraph
     * end itself is not counted, since every segmenter gets it for free.
     *
     * @param other sentence spans of another segmenter for one paragraph's text, or null when it has no output
     */
    public static Map<String, Object> agreement(Book book, Function<Paragraph, List<int[]>> other) {
        Map<String, List<int[]>> core = coreSentenceSpans(book);
        int paragraphs = 0;
        int identical = 0;
        int coreBoundaries = 0;
        int otherBoundaries = 0;
        int agreed = 0;
        List<String> differences = new ArrayList<>();
        for (Paragraph p : book.paragraphs()) {
            if (p.text().isBlank()) {
                continue;
            }
            paragraphs++;
            List<int[]> c = core.get(p.id());
            List<int[]> o = other.apply(p);
            if (same(c, o)) {
                identical++;
            } else {
                differences.add(p.id() + ": core " + show(p.text(), c) + " | other " + show(p.text(), o));
            }
            List<Integer> cb = internalEnds(c);
            List<Integer> ob = internalEnds(o);
            coreBoundaries += cb.size();
            otherBoundaries += ob.size();
            for (Integer b : ob) {
                if (cb.contains(b)) {
                    agreed++;
                }
            }
        }
        Map<String, Object> m = Json.obj();
        m.put("paragraphs", paragraphs);
        m.put("paragraphsIdentical", identical);
        m.put("coreInternalBoundaries", coreBoundaries);
        m.put("otherInternalBoundaries", otherBoundaries);
        m.put("agreedInternalBoundaries", agreed);
        m.put("differences", differences);
        return m;
    }

    private static boolean same(List<int[]> a, List<int[]> b) {
        if (a.size() != b.size()) {
            return false;
        }
        for (int i = 0; i < a.size(); i++) {
            if (a.get(i)[0] != b.get(i)[0] || a.get(i)[1] != b.get(i)[1]) {
                return false;
            }
        }
        return true;
    }

    private static List<Integer> internalEnds(List<int[]> spans) {
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i + 1 < spans.size(); i++) {
            out.add(spans.get(i)[1]);
        }
        return out;
    }

    private static String show(String text, List<int[]> spans) {
        List<String> parts = new ArrayList<>();
        for (int[] s : spans) {
            parts.add("[" + text.substring(s[0], s[1]).replace("\r", "\\r").replace("\n", "\\n") + "]");
        }
        return String.join("", parts);
    }

    /** The compact summary of a {@code SegmentationScorer.score} result (its error list dropped). */
    public static Map<String, Object> summary(Map<String, Object> score) {
        Map<String, Object> m = Json.obj();
        for (String k : List.of("cases", "casesAllSentencesRight", "goldBoundaries", "systemBoundaries", "boundariesRight",
                "tokenCases", "tokenCasesRight")) {
            m.put(k, score.get(k));
        }
        return m;
    }

    /** "21/25 cases, boundaries 40/44 (system 45), tokens 2/3" for a score. */
    public static String line(Map<String, Object> score) {
        return score.get("casesAllSentencesRight") + "/" + score.get("cases") + " cases, boundaries "
                + score.get("boundariesRight") + "/" + score.get("goldBoundaries") + " (system "
                + score.get("systemBoundaries") + "), tokens " + score.get("tokenCasesRight") + "/" + score.get("tokenCases");
    }

    /** Integer value of a score field. */
    public static int count(Map<String, Object> score, String key) {
        return ((Number) score.get(key)).intValue();
    }

    /** Keeps a timed result observable so that the JIT cannot discard the work that produced it. */
    public static void consume(long value) {
        sink = sink + value;
    }

    /** Best wall time of {@code rounds} timed runs, after {@code warmup} untimed ones, in milliseconds. */
    public static double bestMillis(int warmup, int rounds, Runnable work) {
        for (int i = 0; i < warmup; i++) {
            work.run();
        }
        long best = Long.MAX_VALUE;
        for (int i = 0; i < rounds; i++) {
            long t0 = System.nanoTime();
            work.run();
            best = Math.min(best, System.nanoTime() - t0);
        }
        return Math.round(best / 10_000.0) / 100.0;
    }

    /** Writes a report as pretty JSON under target/eval-reports and echoes it to standard output. */
    public static void writeReport(String name, Map<String, Object> report) {
        String json = Json.writePretty(report);
        Path dir = Path.of(System.getProperty("literarynlp.evalReports", "target/eval-reports"));
        try {
            Files.createDirectories(dir);
            Files.writeString(dir.resolve(name + ".json"), json, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        System.out.println("=== eval report " + name + " ===");
        System.out.println(json);
    }
}
