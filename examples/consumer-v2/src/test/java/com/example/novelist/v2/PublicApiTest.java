package com.example.novelist.v2;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.lang.module.ModuleDescriptor;
import java.lang.module.ModuleFinder;
import java.lang.module.ModuleReference;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.dynamisengine.literarynlp.assessment.RecordedReading;
import org.dynamisengine.literarynlp.cli.Main;
import org.dynamisengine.literarynlp.contract.CanonicalJson;
import org.dynamisengine.literarynlp.contract.Outcome;
import org.dynamisengine.literarynlp.journal.AppendRequest;
import org.dynamisengine.literarynlp.journal.Cancellation;
import org.dynamisengine.literarynlp.journal.JournalStore;
import org.dynamisengine.literarynlp.provider.ProviderPlan;
import org.dynamisengine.literarynlp.provider.RulesAnalyzerProvider;
import org.dynamisengine.literarynlp.run.FirstReadingRun;
import org.dynamisengine.literarynlp.run.ScopedCache;
import org.dynamisengine.literarynlp.run.Workspace;
import org.dynamisengine.literarynlp.scope.Projection;
import org.dynamisengine.literarynlp.scope.Scope;
import org.dynamisengine.literarynlp.scope.ManifestMigration;
import org.dynamisengine.literarynlp.scope.SourceManifest;
import org.dynamisengine.literarynlp.scope.SourceSnapshot;
import org.dynamisengine.literarynlp.span.ByteSpan;
import org.dynamisengine.literarynlp.span.ItemSpan;
import org.dynamisengine.literarynlp.span.QuoteBinder;
import org.dynamisengine.literarynlp.span.QuoteBinding;
import org.dynamisengine.literarynlp.span.TextItem;
import org.dynamisengine.literarynlp.span.Units;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 06 step 6 from outside the library: Unicode bytes, exports, dependencies, schemas, restoration, privacy, CLI. */
class PublicApiTest {
    static final String QUOTE = "\u201CRene\u0301e saw \uD842\uDFB7\u5DDD at the gate,\u201D";
    static final String ITEM = "The bell rang twice. " + QUOTE + " said Ines.\nNobody answered.\n" + QUOTE + " said Teo.";

    @TempDir
    Path tmp;

    static Path fixtures() {
        return Path.of(System.getProperty("fixtures"));
    }

    static ModuleDescriptor library() {
        Path jar = Path.of(Main.class.getProtectionDomain().getCodeSource().getLocation().getPath());
        ModuleReference ref = ModuleFinder.of(jar).findAll().iterator().next();
        return ref.descriptor();
    }

    @Test
    void goldenUnicodeBytes() {
        assertEquals("e2809c52656e65cc81652073617720f0a0aeb7e5b79d206174207468652067617465" + "2ce2809d",
                HexFormat.of().formatHex(QUOTE.getBytes(StandardCharsets.UTF_8)));
        assertEquals(new Units(38, 29, 28, 27), Units.of(QUOTE));
        TextItem t = TextItem.ofText("scene-1", ITEM).value();
        QuoteBinding b = QuoteBinder.bind(List.of(t), QUOTE, QuoteBinder.Options.NONE).value();
        assertEquals(List.of(new ByteSpan(21, 59), new ByteSpan(88, 126)), b.matches().stream().map(ItemSpan::span).toList());
    }

    @Test
    @SuppressWarnings("unchecked")
    void canonicalJsonMatchesTheIndependentVectors() throws Exception {
        Map<String, Object> doc = (Map<String, Object>) CanonicalJson.parse(
                Files.readAllBytes(fixtures().resolve("contracts/canonical-json.v1.json")));
        List<Map<String, Object>> accept = (List<Map<String, Object>>) doc.get("accept");
        assertFalse(accept.isEmpty());
        for (Map<String, Object> v : accept) {
            byte[] canonical = CanonicalJson.write(CanonicalJson.parse(((String) v.get("input")).getBytes(StandardCharsets.UTF_8)));
            assertEquals(v.get("canonicalHex"), HexFormat.of().formatHex(canonical), (String) v.get("name"));
        }
    }

    @Test
    void exportedPackagesAndRuntimeDependencies() {
        ModuleDescriptor d = library();
        assertEquals("org.dynamisengine.literarynlp", d.name());
        Set<String> exports = d.exports().stream().map(ModuleDescriptor.Exports::source).collect(Collectors.toCollection(TreeSet::new));
        for (String p : List.of("assessment", "contract", "journal", "ontology", "provider", "revision", "run", "scope", "span",
                "analysis", "interview", "cli")) {
            assertTrue(exports.contains("org.dynamisengine.literarynlp." + p), p);
        }
        Set<String> requires = d.requires().stream().map(ModuleDescriptor.Requires::name).collect(Collectors.toCollection(TreeSet::new));
        assertEquals(Set.of("java.base", "java.management"), requires, "the core needs only the JDK");
        assertEquals("0.2.0", d.rawVersion().orElse("0.2.0").replace("-SNAPSHOT", ""));
    }

    @Test
    void schemaFixturesParse() throws Exception {
        RecordedReading r = RecordedReading.parse(Files.readAllBytes(fixtures().resolve("lit002/recorded-reading-orr-kel.json")))
                .value();
        assertEquals("RECORDED", r.reader().kind());
        SourceSnapshot s = SourceSnapshot.load(fixtures().resolve("lit002/orr-kel")).value();
        assertEquals(5, s.manifest().items().size());
        Outcome<RecordedReading> wrong = RecordedReading.parse("{\"schema\":\"literarynlp.recorded-reading.v9\"}"
                .getBytes(StandardCharsets.UTF_8));
        assertInstanceOf(Outcome.Refused.class, wrong, "an unknown schema is refused");
    }

    @Test
    @SuppressWarnings("unchecked")
    void manifestExtensionsRoundTripThroughThePublicApi() throws Exception {
        // F1 (LIT-002A): an external module reads, exports and reimports a manifest with extensions.
        Path fixture = fixtures().resolve("lit002a/manifest-extensions");
        SourceSnapshot s = SourceSnapshot.load(fixture).value();
        SourceManifest m = s.manifest();
        assertEquals(SourceManifest.SCHEMA_V2, m.encoding());
        assertEquals("sha256:manifest.v1:2e55bb2364ed2827e0a106439341f909b0c03aeeff0020df04b496719ad65c81",
                m.legacyDigest().wire(), "the 0.2.0 release-candidate digest is reproduced for migration");
        byte[] exported = CanonicalJson.write(m.toDocument());
        Path copy = tmp.resolve("manifest-copy");
        Files.createDirectories(copy);
        Files.write(copy.resolve("manifest.json"), exported);
        Files.copy(fixture.resolve("c1.txt"), copy.resolve("c1.txt"));
        Files.copy(fixture.resolve("c2.txt"), copy.resolve("c2.txt"));
        SourceManifest back = SourceSnapshot.load(copy).value().manifest();
        assertEquals(m, back);
        assertEquals(m.digest(), back.digest());
        assertEquals(java.util.Arrays.asList("ferry", null, false, "", "b", "a"),
                ((Map<String, Object>) back.extensions().get("x-shelf")).get("tags"));
        assertEquals(List.of(0L, -1L, 9007199254740991L, -9007199254740991L), back.item("book/c1").extensions().get("x-numbers"));
        ManifestMigration.Receipt receipt = ManifestMigration.verify(m, m.legacyDigest().wire()).value();
        assertTrue(ManifestMigration.verifies(receipt, back));
        String visible = CanonicalJson.writeString(Projection.project(s, Scope.retrospective(m)).value().canonical());
        assertFalse(visible.contains("EXT-CANARY-5Q") || m.toString().contains("EXT-CANARY-5Q"), "extensions stay private");
        assertFalse(m.withExtensions(Map.of()).equals(m), "the extension is part of the manifest");
    }

    @Test
    void restorationAfterATornTail() throws Exception {
        Path dir = tmp.resolve("store");
        JournalStore s = JournalStore.open(dir).value();
        for (int i = 0; i < 3; i++) {
            s.append(new AppendRequest("consumer-entry-" + i, s.head(), "note", Map.of("n", (long) i)), Cancellation.NONE).value();
        }
        Path journal;
        try (var w = Files.walk(dir)) {
            journal = w.filter(f -> f.getFileName().toString().equals("journal.lnj")).findFirst().orElseThrow();
        }
        Files.write(journal, new byte[] {'L', 'N', 'J', '2', 0, 1}, StandardOpenOption.APPEND);
        JournalStore reopened = JournalStore.open(dir).value();
        assertEquals(3, reopened.entries().size(), "committed entries survive; the torn tail is quarantined");
    }

    @Test
    void sourcePrivacyInEveryReaderChannel() throws Exception {
        SourceSnapshot s = SourceSnapshot.load(fixtures().resolve("lit002/orr-kel")).value();
        FirstReadingRun.Result r = FirstReadingRun.run(Workspace.of(s), Scope.firstReading(s.manifest(), "v2/c1"),
                ProviderPlan.core(), List.of(new RulesAnalyzerProvider()), 1, new ScopedCache()).value();
        Projection p = Projection.project(s, Scope.retrospective(s.manifest())).value();
        StringBuilder all = new StringBuilder(CanonicalJson.writeString(p.canonical()));
        r.channels().values().forEach(b -> all.append(new String(b, StandardCharsets.UTF_8)));
        for (String canary : List.of("NOTE-CANARY-2X", "GAP-TITLE-CANARY-4R", "GAP-SYNOPSIS-CANARY-8M")) {
            assertFalse(all.toString().contains(canary), canary);
        }
    }

    @Test
    void thePackagedCliRunsTheAcceptanceScenario() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        int code = Main.run(new String[] {"demo", "--dir", tmp.resolve("demo").toString()}, new PrintStream(out, true,
                StandardCharsets.UTF_8), new PrintStream(err, true, StandardCharsets.UTF_8));
        String text = out.toString(StandardCharsets.UTF_8);
        assertEquals(0, code, text + err.toString(StandardCharsets.UTF_8));
        assertTrue(text.contains("PASSED"), text);
        assertFalse(text.contains("FAIL "), text);
    }
}
