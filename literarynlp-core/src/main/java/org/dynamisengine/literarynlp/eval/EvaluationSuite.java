package org.dynamisengine.literarynlp.eval;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.dynamisengine.literarynlp.booknlp.BookNlpImport;
import org.dynamisengine.literarynlp.editorial.Setting;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.source.Book;
import org.dynamisengine.literarynlp.source.BookJson;
import org.dynamisengine.literarynlp.source.Digests;

/**
 * Runs the qualification fixtures: segmentation cases, labelled stories and minimal pairs. The
 * fixture files are hashed into the report so a score can be tied to the exact labels it used.
 */
public final class EvaluationSuite {
    private EvaluationSuite() {
    }

    /**
     * Runs the suite.
     *
     * @param fixtures the fixtures directory
     * @param which    "dev", "confirmation", "independent" or "all" (dev and confirmation, plus
     *                 independent when {@code fixtures/independent} exists)
     */
    public static Map<String, Object> run(Path fixtures, String which) throws IOException {
        return run(fixtures, which, null);
    }

    /**
     * Runs the suite and, when {@code reference} holds Python BookNLP runs
     * ({@code python-booknlp/input/<doc>.txt} and {@code python-booknlp/runs/<doc>/}), scores them too.
     * The BookNLP document names are {@code dev-<stem>}, {@code confirm-<stem>} and {@code indep-<stem>}.
     */
    public static Map<String, Object> run(Path fixtures, String which, Path reference) throws IOException {
        Map<String, Object> report = Json.obj();
        report.put("schema", "literarynlp.evaluation.v1");
        report.put("java", System.getProperty("java.version"));
        List<String> sets = switch (which) {
            case "dev" -> List.of("dev");
            case "confirmation" -> List.of("confirmation");
            case "independent" -> List.of("independent");
            case "all" -> Files.isDirectory(fixtures.resolve("independent"))
                    ? List.of("dev", "confirmation", "independent") : List.of("dev", "confirmation");
            default -> throw new IllegalArgumentException("--stories must be dev, confirmation, independent or all");
        };
        Map<String, Object> hashes = Json.obj();
        Map<String, Object> segmentation = Json.obj();
        Map<String, Object> stories = Json.obj();
        for (String set : sets) {
            Path seg = fixtures.resolve("segmentation").resolve(set + ".json");
            hashes.put(fixtures.relativize(seg).toString(), Digests.sha256(Files.readAllBytes(seg)));
            segmentation.put(set, SegmentationScorer.score(Json.parseObject(BookJson.readStrictUtf8(seg))));
            try (var files = Files.list(fixtures.resolve(set))) {
                List<Path> books = new ArrayList<>(files.filter(p -> p.getFileName().toString().endsWith(".book.json")).sorted()
                        .toList());
                for (Path bookPath : books) {
                    String stem = bookPath.getFileName().toString().replace(".book.json", "");
                    Path labels = bookPath.resolveSibling(stem + ".labels.json");
                    Path setting = bookPath.resolveSibling(stem + ".setting.json");
                    for (Path p : List.of(bookPath, labels, setting)) {
                        hashes.put(fixtures.relativize(p).toString(), Digests.sha256(Files.readAllBytes(p)));
                    }
                    Book book = BookJson.read(bookPath);
                    Map<String, Object> labelMap = Json.parseObject(BookJson.readStrictUtf8(labels));
                    Map<String, Object> story = StoryEvaluator.evaluate(book, labelMap, Setting.read(setting));
                    String doc = switch (set) {
                        case "dev" -> "dev-";
                        case "confirmation" -> "confirm-";
                        default -> "indep-";
                    } + stem;
                    if (reference != null) {
                        Path input = reference.resolve("python-booknlp/input/" + doc + ".txt");
                        Path runDir = reference.resolve("python-booknlp/runs/" + doc);
                        if (Files.exists(input) && Files.isDirectory(runDir)) {
                            BookNlpImport.Result imported = BookNlpImport.read(book, input, runDir, doc);
                            Map<String, Object> cmp = BookNlpComparison.score(book, imported, labelMap);
                            cmp.put("source", "genuine Python BookNLP 1.0.7 (small) outputs, imported and verified");
                            story.put("pythonBookNlp", cmp);
                        }
                    }
                    stories.put(set + "/" + stem, story);
                }
            }
        }
        Path pairs = fixtures.resolve("pairs").resolve("pairs.json");
        hashes.put(fixtures.relativize(pairs).toString(), Digests.sha256(Files.readAllBytes(pairs)));
        report.put("fixtureHashes", hashes);
        report.put("segmentation", segmentation);
        report.put("stories", stories);
        report.put("pairs", PairRunner.summary(PairRunner.run(Json.parseObject(BookJson.readStrictUtf8(pairs)))));
        // The frozen expectations above stay the historical record. Where a policy overlay restates an
        // expectation (F3, LIT-002A), the policy-aware result is reported beside them, never in their place.
        Path policy = fixtures.resolve("pairs").resolve("policy-0.2.0.json");
        if (Files.exists(policy)) {
            hashes.put(fixtures.relativize(policy).toString(), Digests.sha256(Files.readAllBytes(policy)));
            Map<String, Object> aware = new LinkedHashMap<>();
            aware.put("policy", "pairs/policy-0.2.0.json");
            aware.putAll(PairRunner.summary(PairRunner.run(Json.parseObject(BookJson.readStrictUtf8(pairs)),
                    Json.parseObject(BookJson.readStrictUtf8(policy)))));
            report.put("pairsPolicyAware", aware);
        }
        return report;
    }
}
