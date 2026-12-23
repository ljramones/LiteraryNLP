package org.dynamisengine.literarynlp.journal;

import static org.dynamisengine.literarynlp.journal.J.open;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.dynamisengine.literarynlp.contract.CanonicalJson;
import org.dynamisengine.literarynlp.contract.Outcome;
import org.dynamisengine.literarynlp.contract.Status;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * K9 crash campaign. Simulated torn writes (in-process, seeded, 1,000 cases) are distinct from real
 * subprocess terminations (halts at each boundary and forced kills at varying moments).
 */
class CrashCampaignTest {
    static final long SEED = 0x11E002L;
    static final int CASES = 1000;

    @TempDir
    Path tmp;

    /** A torn-write injector configured per case. */
    static final class Torn implements Faults {
        double fraction = -1;
        int written = -1;
        int frameLength;

        @Override
        public int tornWriteAfter(long sequence, int length) {
            if (fraction < 0) {
                return -1;
            }
            frameLength = length;
            written = (int) Math.min(length, Math.floor(fraction * (length + 1)));
            return written;
        }
    }

    @Test
    void aSeededCampaignOfAThousandTornRecordWritesNeverLosesAnAcknowledgedDecision() throws IOException {
        Random rnd = new Random(SEED);
        List<Object> failures = new ArrayList<>();
        int rolledForward = 0;
        int quarantined = 0;
        int nothingWritten = 0;
        Path dir = null;
        Set<String> acknowledged = new LinkedHashSet<>();
        for (int c = 0; c < CASES; c++) {
            if (c % 100 == 0) {
                dir = tmp.resolve("store-" + c / 100);
                acknowledged.clear();
            }
            Torn torn = new Torn();
            torn.fraction = rnd.nextInt(10) == 0 ? (rnd.nextBoolean() ? 0.0 : 1.0) : rnd.nextDouble();
            JournalStore s = J.open(dir, torn);
            long before = s.entries().size();
            String key = "campaign-case-" + c;
            String text = randomText(rnd);
            Outcome<Commit> r = s.append(new AppendRequest(key, s.head(), "decision", Map.of("text", text)), Cancellation.NONE);
            assertTrue(r instanceof Outcome.Refused<Commit> f && f.status().equals(Status.UNKNOWN), "case " + c);
            JournalStore re = open(dir);
            RecoveryReport rep = re.recovery();
            boolean complete = torn.written == torn.frameLength;
            long expectTail = complete ? 0 : torn.written;
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("case", (long) c);
            row.put("sequence", before + 1);
            row.put("frameLength", (long) torn.frameLength);
            row.put("tornAt", (long) torn.written);
            row.put("committed", rep.committed());
            row.put("quarantined", rep.quarantinedBytes());
            row.put("rolledForward", rep.rolledForward());
            failures.add(row);
            assertFalse(rep.readOnly(), "case " + c + ": " + rep.readOnlyReason());
            assertEquals(before + (complete ? 1 : 0), rep.committed(), "case " + c);
            assertEquals(expectTail, rep.quarantinedBytes(), "case " + c);
            assertEquals(complete, re.lookup(key).isPresent(), "case " + c);
            for (String k : acknowledged) {
                assertTrue(re.lookup(k).isPresent(), "case " + c + " lost acknowledged " + k);
            }
            if (complete) {
                rolledForward++;
                acknowledged.add(key);
                assertEquals(text, re.entries().getLast().body().get("text"));
            } else if (torn.written == 0) {
                nothingWritten++;
            } else {
                quarantined++;
            }
            if (rnd.nextBoolean()) {
                String k = "campaign-ok-" + c;
                assertTrue(re.append(new AppendRequest(k, re.head(), "decision", Map.of("text", randomText(rnd))),
                        Cancellation.NONE) instanceof Outcome.Complete);
                acknowledged.add(k);
            }
        }
        assertEquals(CASES, rolledForward + quarantined + nothingWritten);
        assertTrue(quarantined > 700 && rolledForward > 20 && nothingWritten > 20,
                "the campaign reaches every outcome: " + rolledForward + "/" + quarantined + "/" + nothingWritten);
        Map<String, Object> doc = new LinkedHashMap<>();
        doc.put("schema", "literarynlp.crash-campaign.v1");
        doc.put("kind", "simulated torn record writes (in-process)");
        doc.put("seed", SEED);
        doc.put("cases", (long) CASES);
        doc.put("rolledForward", (long) rolledForward);
        doc.put("quarantined", (long) quarantined);
        doc.put("nothingWritten", (long) nothingWritten);
        doc.put("failures", 0L);
        doc.put("offsets", failures);
        Path out = Path.of("target", "lit002-reports");
        Files.createDirectories(out);
        Files.write(out.resolve("crash-campaign.json"), CanonicalJson.write(doc));
    }

    private static String randomText(Random rnd) {
        String[] parts = {"Ada", "Wren", "the rope", "Ren\u00e9e", "\uD842\uDFB7\u5DDD", "\u0645\u0631\u062D\u0628\u0627", "\n",
            "\"quoted\"", "\u00e9", "lantern", "\uD83C\uDDEB\uD83C\uDDF7"};
        StringBuilder b = new StringBuilder();
        int n = rnd.nextInt(40);
        for (int i = 0; i < n; i++) {
            b.append(parts[rnd.nextInt(parts.length)]).append(' ');
        }
        return b.toString();
    }

    private Process writer(Path dir, String prefix, int count, String halt, long haltSeq, int torn) throws IOException {
        String cp = System.getProperty("surefire.test.class.path", System.getProperty("java.class.path"));
        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        ProcessBuilder pb = new ProcessBuilder(java, "-cp", cp, JournalWriterMain.class.getName(), dir.toString(), prefix,
                Integer.toString(count), halt, Long.toString(haltSeq), Integer.toString(torn));
        pb.redirectErrorStream(true);
        return pb.start();
    }

    private static List<String> acks(Process p) throws IOException {
        List<String> out = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                out.add(line);
            }
        }
        return out;
    }

    @Test
    void realProcessTerminationAtEachWriteBoundaryRecovers() throws Exception {
        Map<String, Integer> expected = new LinkedHashMap<>();
        expected.put("BEFORE_RECORD", 3);
        expected.put("AFTER_RECORD", 4);
        expected.put("AFTER_HEAD_TEMP", 4);
        expected.put("BEFORE_ACK", 4);
        expected.put("torn", 3);
        for (Map.Entry<String, Integer> e : expected.entrySet()) {
            Path dir = tmp.resolve("halt-" + e.getKey());
            Process p = writer(dir, "keyhalt", 10, e.getKey(), 4, 57);
            List<String> out = acks(p);
            assertTrue(p.waitFor(60, TimeUnit.SECONDS));
            assertEquals("torn".equals(e.getKey()) ? 87 : 86, p.exitValue(), e.getKey() + " " + out);
            assertEquals(List.of("ack keyhalt-0", "ack keyhalt-1", "ack keyhalt-2"), out, e.getKey());
            JournalStore re = open(dir);
            assertFalse(re.readOnly(), e.getKey());
            assertEquals((long) e.getValue(), re.recovery().committed(), e.getKey());
            assertEquals("torn".equals(e.getKey()) ? 57L : 0L, re.recovery().quarantinedBytes(), e.getKey());
            assertEquals(e.getValue() == 4, re.lookup("keyhalt-3").isPresent(), e.getKey() + ": look up before resubmitting");
        }
    }

    @Test
    void forcedKillsAtVaryingMomentsNeverLoseAnAcknowledgedDecision() throws Exception {
        Random rnd = new Random(SEED + 1);
        for (int round = 0; round < 6; round++) {
            Path dir = tmp.resolve("kill-" + round);
            Process p = writer(dir, "killer-w", 1_000_000, "none", -1, 0);
            int target = 3 + rnd.nextInt(60);
            List<String> acked = new ArrayList<>();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = r.readLine()) != null) {
                    if (line.startsWith("ack ")) {
                        acked.add(line.substring(4));
                    }
                    if (acked.size() >= target) {
                        p.destroyForcibly();
                        break;
                    }
                }
            }
            assertTrue(p.waitFor(60, TimeUnit.SECONDS));
            JournalStore re = open(dir);
            assertFalse(re.readOnly(), "round " + round + ": " + re.recovery());
            for (String k : acked) {
                assertTrue(re.lookup(k).isPresent(), "round " + round + " lost " + k);
            }
            assertTrue(re.entries().size() >= acked.size());
        }
    }

    @Test
    void competingWriterProcessesInterleaveWithoutLossOrDuplicates() throws Exception {
        Path dir = tmp.resolve("multi");
        open(dir);
        List<Process> ps = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            ps.add(writer(dir, "process-" + i, 40, "none", -1, 0));
        }
        Set<String> acked = new LinkedHashSet<>();
        for (Process p : ps) {
            for (String line : acks(p)) {
                if (line.startsWith("ack ")) {
                    acked.add(line.substring(4));
                }
            }
            assertTrue(p.waitFor(120, TimeUnit.SECONDS));
            assertEquals(0, p.exitValue());
        }
        assertEquals(120, acked.size());
        JournalStore re = open(dir);
        assertEquals(120, re.entries().size());
        for (String k : acked) {
            assertTrue(re.lookup(k).isPresent(), k);
        }
    }
}
