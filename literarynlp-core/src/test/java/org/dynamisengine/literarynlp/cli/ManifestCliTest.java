package org.dynamisengine.literarynlp.cli;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.dynamisengine.literarynlp.Fixtures;
import org.dynamisengine.literarynlp.contract.CanonicalJson;
import org.dynamisengine.literarynlp.scope.SourceSnapshot;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** F1 (LIT-002A): the manifest round trip through the command line. */
class ManifestCliTest {
    static final Path FIXTURE = Fixtures.root().resolve("lit002a/manifest-extensions");
    static final String HANDOFF_DIGEST = "sha256:manifest.v1:2e55bb2364ed2827e0a106439341f909b0c03aeeff0020df04b496719ad65c81";
    static final List<String> PRIVATE = List.of("EXT-CANARY-5Q", "x-private-note", "x-review", "x-shelf", "\u00e9tat", "teal");

    record Run(int code, String out, String err) {
    }

    static Run run(String... args) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        int code = Main.run(args, new PrintStream(out, true, StandardCharsets.UTF_8), new PrintStream(err, true, StandardCharsets.UTF_8));
        return new Run(code, out.toString(StandardCharsets.UTF_8), err.toString(StandardCharsets.UTF_8));
    }

    static void assertPrivate(Run r) {
        for (String p : PRIVATE) {
            assertFalse(r.out().contains(p) || r.err().contains(p), "extension content stays private");
        }
    }

    @Test
    void reportsEncodingDigestsAndCountsButNoExtensionContent() throws Exception {
        Run r = run("manifest", FIXTURE.toString());
        assertEquals(0, r.code(), r.err());
        Map<String, Object> report = CanonicalJson.parseCanonicalObject(r.out().strip().getBytes(StandardCharsets.UTF_8));
        assertEquals("literarynlp.manifest.v2", report.get("encoding"));
        assertEquals(HANDOFF_DIGEST, report.get("legacyDigest"));
        assertEquals(SourceSnapshot.load(FIXTURE).value().manifest().digest().wire(), report.get("digest"));
        assertEquals(27L, report.get("extensionValues"));
        assertPrivate(r);
        Run legacy = run("manifest", Fixtures.root().resolve("lit002/orr-kel").toString());
        assertEquals(0, legacy.code());
        assertTrue(legacy.out().contains("\"encoding\":\"literarynlp.manifest.v1\""));
        assertTrue(legacy.out().contains("f1039f12757629b5ce3496f7b035baa2fc5209870768a28fa43946823fd5fda1"));
        assertFalse(legacy.out().contains("legacyDigest"), "no second digest when there is nothing to migrate");
    }

    @Test
    void exportAndReimportGiveTheSameManifestAndNothingIsOverwritten(@TempDir Path dir) throws Exception {
        Path copy = dir.resolve("copy");
        Files.createDirectories(copy);
        Path exported = copy.resolve("manifest.json");
        Run r = run("manifest", FIXTURE.toString(), "--export", exported.toString());
        assertEquals(0, r.code(), r.err());
        assertPrivate(r);
        byte[] bytes = Files.readAllBytes(exported);
        assertArrayEquals(CanonicalJson.write(SourceSnapshot.load(FIXTURE).value().manifest().toDocument()), bytes);
        Files.copy(FIXTURE.resolve("c1.txt"), copy.resolve("c1.txt"));
        Files.copy(FIXTURE.resolve("c2.txt"), copy.resolve("c2.txt"));
        Run again = run("manifest", copy.toString());
        assertEquals(r.out().replace("\"exported\":\"manifest.json\",", ""), again.out(),
                "the reimported manifest reports the same digests");
        assertEquals(SourceSnapshot.load(FIXTURE).value().manifest(), SourceSnapshot.load(copy).value().manifest());
        // An export never overwrites: not its own earlier output, and not the user's source manifest.
        Run twice = run("manifest", FIXTURE.toString(), "--export", exported.toString());
        assertEquals(2, twice.code());
        assertArrayEquals(bytes, Files.readAllBytes(exported));
        byte[] original = Files.readAllBytes(FIXTURE.resolve("manifest.json"));
        Run onto = run("manifest", FIXTURE.toString(), "--export", FIXTURE.resolve("manifest.json").toString());
        assertEquals(2, onto.code());
        assertArrayEquals(original, Files.readAllBytes(FIXTURE.resolve("manifest.json")), "the source is never rewritten");
    }

    @Test
    void migrationIsVerifiedOrRefused() throws Exception {
        Run ok = run("manifest", FIXTURE.toString(), "--migrate", HANDOFF_DIGEST);
        assertEquals(0, ok.code(), ok.err());
        Map<String, Object> report = CanonicalJson.parseCanonicalObject(ok.out().strip().getBytes(StandardCharsets.UTF_8));
        @SuppressWarnings("unchecked")
        Map<String, Object> receipt = (Map<String, Object>) report.get("receipt");
        assertEquals(HANDOFF_DIGEST, receipt.get("from"));
        assertEquals(report.get("digest"), receipt.get("to"));
        assertEquals(true, receipt.get("verified"));
        assertTrue(((String) report.get("receiptDigest")).startsWith("sha256:manifest-migration.v1:"));
        Run stale = run("manifest", FIXTURE.toString(), "--migrate",
                "sha256:manifest.v1:f1039f12757629b5ce3496f7b035baa2fc5209870768a28fa43946823fd5fda1");
        assertEquals(3, stale.code());
        assertTrue(stale.err().contains("STALE"));
        assertPrivate(stale);
    }

    @Test
    void refusalsNameTheProblemWithoutQuotingExtensions(@TempDir Path dir) throws Exception {
        String text = Files.readString(FIXTURE.resolve("manifest.json"), StandardCharsets.UTF_8);
        Map<String, String> cases = Map.of(
                "critical", text.replace("\"x-review\":", "\"critical\": [\"x-review\"], \"x-review\":"),
                "duplicate", text.replace("\"pass\": 2,", "\"pass\": 2, \"pass\": 3,"),
                "coerced", text.replace("\"x-private-note\":", "\"gapVisible\": \"no\", \"x-private-note\":"));
        for (Map.Entry<String, String> c : cases.entrySet()) {
            Path d = dir.resolve(c.getKey());
            Files.createDirectories(d);
            Files.writeString(d.resolve("manifest.json"), c.getValue(), StandardCharsets.UTF_8);
            Run r = run("manifest", d.toString());
            assertEquals(3, r.code(), c.getKey());
            assertTrue(r.err().startsWith("refused: "), c.getKey());
            assertTrue(r.out().isEmpty(), c.getKey());
            assertFalse(r.err().contains("EXT-CANARY-5Q") || r.err().contains("teal"), c.getKey());
        }
    }
}
