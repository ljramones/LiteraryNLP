package org.dynamisengine.literarynlp.comparison;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.dynamisengine.literarynlp.json.Json;
import org.junit.jupiter.api.Test;

/**
 * Task 7: Stanford CoreNLP is reference-only. Reads the local clone (never builds or modifies it) to
 * record its licence and whether any model weights are present, and asserts that no CoreNLP class is on
 * the comparison class path. The clone's location is configured explicitly ({@code -Dliterarynlp.corenlp} or
 * {@code LITERARYNLP_CORENLP}); unconfigured, the test is skipped and reported as such, and a configured
 * location that is not a clone fails.
 */
class CoreNlpReferenceTest {

    @Test
    void cloneIsGplAndHasNoModels() throws IOException {
        java.util.Optional<Path> configured = EvalSupport.corenlpClone();
        assumeTrue(configured.isPresent(), "CoreNLP comparison not configured (-Dliterarynlp.corenlp=<clone> or "
                + "LITERARYNLP_CORENLP): reported as skipped, which is not a pass");
        Path clone = configured.get();
        assertTrue(Files.isDirectory(clone) && Files.isRegularFile(clone.resolve("LICENSE.txt")),
                "the configured CoreNLP location is not a CoreNLP clone: a misconfigured comparison fails, it does not skip");
        String licence = Files.readString(clone.resolve("LICENSE.txt"));
        assertTrue(licence.contains("GNU GENERAL PUBLIC LICENSE") && licence.contains("Version 3, 29 June 2007"),
                "LICENSE.txt is expected to be the GPL v3 text");
        String readme = Files.readString(clone.resolve("README.md"));
        assertTrue(readme.contains("GNU General Public License (v2 or later)"));
        String pom = Files.readString(clone.resolve("pom.xml"));
        String version = pom.replaceAll("(?s).*?<artifactId>stanford-corenlp</artifactId>\\s*<version>([^<]+)</version>.*", "$1");

        List<String> modelFiles = new ArrayList<>();
        long[] modelBytes = {0};
        Files.walkFileTree(clone, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                return dir.getFileName() != null && dir.getFileName().toString().equals(".git")
                        ? FileVisitResult.SKIP_SUBTREE : FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path p, BasicFileAttributes attrs) {
                String n = p.getFileName().toString();
                if (n.contains("models") && n.endsWith(".jar") || n.endsWith(".ser.gz") || n.endsWith(".tagger")) {
                    modelFiles.add(clone.relativize(p).toString());
                    modelBytes[0] += attrs.size();
                }
                return FileVisitResult.CONTINUE;
            }
        });
        boolean heidelTimeNeedsTreeTagger = Files.readString(
                clone.resolve("src/edu/stanford/nlp/time/HeidelTimeAnnotator.java")).contains("TreeTagger");

        Map<String, Object> report = Json.obj();
        report.put("version", version);
        report.put("licenceFile", "LICENSE.txt: GNU GPL v3 text");
        report.put("readme", "README.md: 'GNU General Public License (v2 or later)'");
        report.put("modelFilesInClone", modelFiles);
        report.put("modelBytesInClone", modelBytes[0]);
        report.put("heidelTimeAnnotatorMentionsTreeTagger", heidelTimeNeedsTreeTagger);
        report.put("offlineComparisonHere", "not run: no models jar in the clone or the Maven caches, and the clone must "
                + "not be built; tokenize/ssplit are rule-based and would need only the code jar, which was not fetched");
        EvalSupport.writeReport("corenlp-reference", report);
        System.out.println("[corenlp] " + version + ", models in clone: " + modelFiles.size() + " (" + modelBytes[0] + " bytes)");
        assertEquals(List.of(), modelFiles, "a CoreNLP model file appeared in the clone; record it in TOOL-DECISIONS.md");
    }

    @Test
    void noCoreNlpClassOnTheClassPath() {
        assertThrows(ClassNotFoundException.class, () -> Class.forName("edu.stanford.nlp.pipeline.StanfordCoreNLP"));
    }
}
