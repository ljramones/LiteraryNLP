package org.dynamisengine.literarynlp.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * F2 (LIT-002A): machine-readable CLI output is byte-identical for identical input, across fresh JVMs and
 * locales. In the handoff, interview payloads and evaluation summaries were built with {@code Map.of}, whose
 * iteration order changes with each launch: 10 launches of {@code questions --json} gave 7 different byte
 * streams, and the evaluation report and the decision log varied the same way.
 */
class CliDeterminismTest {
    static final Path FIXTURES = Path.of(System.getProperty("literarynlp.fixtures", "../fixtures"));
    static final Path BOOK = FIXTURES.resolve("dev/lantern-ferry.book.json");
    static final Path SETTING = FIXTURES.resolve("dev/lantern-ferry.setting.json");
    static final String[][] LOCALES = {{"en", "US"}, {"tr", "TR"}};

    @TempDir
    Path tmp;

    static String run(String[] locale, String... args) throws Exception {
        String cp = System.getProperty("surefire.test.class.path", System.getProperty("java.class.path"));
        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        List<String> cmd = new ArrayList<>(List.of(java, "-Duser.language=" + locale[0], "-Duser.country=" + locale[1],
                "-Dfile.encoding=UTF-8", "-cp", cp, Main.class.getName()));
        cmd.addAll(List.of(args));
        Process p = new ProcessBuilder(cmd).redirectError(ProcessBuilder.Redirect.DISCARD).start();
        String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertTrue(p.waitFor(120, TimeUnit.SECONDS));
        assertEquals(0, p.exitValue(), String.join(" ", args));
        return out;
    }

    @Test
    void questionsJsonIsByteIdenticalAcrossTenFreshJvmsInTwoLocales() throws Exception {
        Set<String> seen = new LinkedHashSet<>();
        for (int i = 0; i < 10; i++) {
            seen.add(run(LOCALES[i % 2], "questions", BOOK.toString(), "--setting", SETTING.toString(), "--json",
                    "--top", "100000", "--effects", "3"));
        }
        assertEquals(1, seen.size(), "distinct outputs in 10 launches");
        assertTrue(seen.iterator().next().contains("\"payload\""), "the payloads are part of the compared bytes");
    }

    @Test
    void theEvaluationReportAndShowAreByteIdenticalAcrossLaunchesAndLocales() throws Exception {
        Set<String> reports = new LinkedHashSet<>();
        Set<String> shows = new LinkedHashSet<>();
        for (int i = 0; i < 4; i++) {
            Path out = tmp.resolve("eval-" + i + ".json");
            run(LOCALES[i % 2], "eval", FIXTURES.toString(), "--stories", "dev", "--out", out.toString());
            reports.add(Files.readString(out));
            shows.add(run(LOCALES[i % 2], "show", BOOK.toString(), "--question", "Q:speaker:q:ch3.p8:64-76", "--setting",
                    SETTING.toString()));
        }
        assertEquals(1, reports.size(), "distinct evaluation reports in 4 launches");
        assertTrue(reports.iterator().next().contains("\"passed\""));
        assertEquals(1, shows.size());
    }

    @Test
    void aDecisionLogWrittenInFreshJvmsIsByteIdentical() throws Exception {
        Set<String> logs = new LinkedHashSet<>();
        for (int i = 0; i < 4; i++) {
            Path log = tmp.resolve("log-" + i + ".jsonl");
            for (String q : new String[] {"Q:speaker:q:ch3.p8:64-76", "Q:travel:ch3.p1[42,49)",
                    "Q:identity:same:e:ch1.p8:1-7|e:ch1.p8:47-55"}) {
                run(LOCALES[i % 2], "decide", BOOK.toString(), "--question", q, "--type", "CONFIRM", "--decisions",
                        log.toString(), "--setting", SETTING.toString());
            }
            logs.add(Files.readString(log));
        }
        assertEquals(1, logs.size(), "distinct decision logs in 4 launches");
    }

    @Test
    void theDemonstrationTranscriptIsByteIdenticalInTwoLocales() throws Exception {
        Set<String> transcripts = new LinkedHashSet<>();
        for (String[] locale : LOCALES) {
            transcripts.add(run(locale, "demo"));
        }
        assertEquals(1, transcripts.size(), "the transcript prints no store-specific identity or timing");
        assertTrue(transcripts.iterator().next().contains("PASSED "));
    }
}
