package org.dynamisengine.literarynlp.run;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.dynamisengine.literarynlp.contract.CanonicalJson;
import org.junit.jupiter.api.Test;

/**
 * H2 / EPI-03 / Q03 / Q12: zero observed leaks across 12 hidden changes x 10 channels, in every
 * configuration (10 x 10 in LIT-002; LIT-002A F5 added a manifest extension and an approved alias).
 */
class LeakMatrixTest {

    @Test
    void hiddenChangesLeaveEveryChannelByteIdenticalWithOneAndSixteenWorkers() throws IOException {
        Map<String, Object> report = new LinkedHashMap<>();
        for (int workers : new int[] {1, 16}) {
            Map<String, byte[]> base = LeakMatrix.channels(LeakMatrix.base(), workers);
            assertEquals(FirstReadingRun.CHANNELS, new ArrayList<>(base.keySet()));
            List<Object> cells = new ArrayList<>();
            int identical = 0;
            for (Map.Entry<String, Workspace> p : LeakMatrix.perturbations().entrySet()) {
                Map<String, byte[]> got = LeakMatrix.channels(p.getValue(), workers);
                for (String c : FirstReadingRun.CHANNELS) {
                    assertArrayEquals(base.get(c), got.get(c), p.getKey() + " x " + c + " (workers " + workers + ")");
                    identical++;
                    Map<String, Object> cell = new LinkedHashMap<>();
                    cell.put("perturbation", p.getKey());
                    cell.put("channel", c);
                    cell.put("result", "IDENTICAL");
                    cells.add(cell);
                }
                for (byte[] v : got.values()) {
                    String s = new String(v, StandardCharsets.UTF_8);
                    for (String canary : LeakMatrix.CANARIES) {
                        assertFalse(s.contains(canary), canary + " leaked in " + p.getKey());
                    }
                }
            }
            assertEquals(12 * 10, identical);
            assertEquals(12, LeakMatrix.perturbations().size());
            Map<String, byte[]> positive = LeakMatrix.channels(LeakMatrix.visibleChange(), workers);
            List<Object> sensitivity = new ArrayList<>();
            for (String c : FirstReadingRun.CHANNELS) {
                boolean changed = !java.util.Arrays.equals(base.get(c), positive.get(c));
                Map<String, Object> cell = new LinkedHashMap<>();
                cell.put("channel", c);
                cell.put("changed", changed);
                sensitivity.add(cell);
                assertTrue(changed, "positive control must change " + c);
            }
            Map<String, Object> cfg = new LinkedHashMap<>();
            cfg.put("cells", cells);
            cfg.put("positiveControl", sensitivity);
            report.put("workers-" + workers, cfg);
        }
        assertEquals(LeakMatrix.digests(1), LeakMatrix.digests(16), "worker count changes nothing");
        Path out = Path.of("target", "lit002-reports");
        Files.createDirectories(out);
        Map<String, Object> doc = new LinkedHashMap<>();
        doc.put("schema", "literarynlp.h2-matrix.v1");
        doc.put("fixture", "ScopeFixtures.draft first reading through s3");
        doc.put("perturbations", new ArrayList<Object>(LeakMatrix.perturbations().keySet()));
        doc.put("channels", new ArrayList<Object>(FirstReadingRun.CHANNELS));
        doc.put("inapplicable", List.of());
        doc.put("configurations", report);
        Files.write(out.resolve("h2-matrix.json"), CanonicalJson.write(doc));
    }

    @Test
    void twoFreshJvmsInRootAndTurkishLocalesAgreeByteForByte() throws Exception {
        String expected = CanonicalJson.writeString(Map.of("digests", LeakMatrix.digests(1)));
        String cp = System.getProperty("surefire.test.class.path", System.getProperty("java.class.path"));
        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        List<String> seen = new ArrayList<>();
        for (String[] cfg : new String[][] {{"und", "1", "en", "US"}, {"und", "16", "en", "US"}, {"tr-TR", "1", "tr", "TR"},
                {"tr-TR", "16", "tr", "TR"}}) {
            ProcessBuilder pb = new ProcessBuilder(java, "-Duser.language=" + cfg[2], "-Duser.country=" + cfg[3],
                    "-Dfile.encoding=UTF-8", "-cp", cp, LeakMatrix.class.getName(), cfg[0], cfg[1]);
            pb.redirectErrorStream(true);
            Process p = pb.start();
            String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8).strip();
            assertTrue(p.waitFor(120, TimeUnit.SECONDS));
            assertEquals(0, p.exitValue(), out);
            assertEquals(expected, out, "locale " + cfg[0] + " workers " + cfg[1]);
            seen.add(out);
        }
        assertEquals(4, seen.size());
        assertNotEquals("", expected);
    }
}
