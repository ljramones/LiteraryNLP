package org.dynamisengine.literarynlp.scope;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.UnaryOperator;
import org.dynamisengine.literarynlp.assessment.Assessments;
import org.dynamisengine.literarynlp.assessment.RecordedReading;
import org.dynamisengine.literarynlp.contract.CanonicalJson;
import org.dynamisengine.literarynlp.contract.Outcome;
import org.dynamisengine.literarynlp.contract.Status;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.run.LeakMatrix;
import org.dynamisengine.literarynlp.run.Workspace;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * F1 (LIT-002A): lossless, private manifest extensions. Every case here failed or was impossible on the
 * LIT-002 handoff, whose reader dropped unknown members (.work/lit002a/f1-on-handoff.log).
 */
class ManifestExtensionsTest {
    static final Path FIXTURE = org.dynamisengine.literarynlp.Fixtures.root().resolve("lit002a/manifest-extensions");
    static final String CANARY = "EXT-CANARY-5Q";
    /** The digest the LIT-002 handoff (92f845f) computed for the fixture: extensions omitted. */
    static final String HANDOFF_DIGEST = "sha256:manifest.v1:2e55bb2364ed2827e0a106439341f909b0c03aeeff0020df04b496719ad65c81";
    /** The orr-kel manifest digest recorded in fixtures/lit002/recorded-reading-orr-kel.json. */
    static final String ORR_KEL_DIGEST = "sha256:manifest.v1:f1039f12757629b5ce3496f7b035baa2fc5209870768a28fa43946823fd5fda1";
    /** Extension member names of the fixture, which must never reach a reader or a message. */
    static final List<String> NAMES = List.of("x-shelf", "x-review", "x-private-note", "x-scripts", "x-numbers", "\u00e9tat",
            "e\u0301tat", "teal");

    static SourceManifest fixture() throws IOException {
        return SourceSnapshot.load(FIXTURE).value().manifest();
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> raw() throws IOException {
        return (Map<String, Object>) CanonicalJson.parse(Files.readAllBytes(FIXTURE.resolve("manifest.json")));
    }

    static Outcome<SourceManifest> read(Map<String, Object> doc) {
        return SourceManifest.fromCanonical(doc);
    }

    static Outcome<SourceManifest> readBytes(byte[] bytes) {
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> m = (Map<String, Object>) CanonicalJson.parse(bytes);
            return read(m);
        } catch (CanonicalJson.CanonicalJsonException e) {
            return Outcome.refused(Status.INVALID_INPUT, e.getMessage());
        }
    }

    /** A deep mutable copy of a parsed document, so a case can change one value. */
    @SuppressWarnings("unchecked")
    static <T> T mutable(Object v) {
        return (T) switch (v) {
            case Map<?, ?> m -> {
                Map<String, Object> o = new LinkedHashMap<>();
                m.forEach((k, x) -> o.put((String) k, mutable(x)));
                yield o;
            }
            case List<?> l -> {
                List<Object> o = new ArrayList<>();
                l.forEach(x -> o.add(mutable(x)));
                yield o;
            }
            case null -> null;
            default -> v;
        };
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> item(Map<String, Object> doc, String key) {
        for (Object o : (List<Object>) doc.get("items")) {
            if (key.equals(((Map<String, Object>) o).get("key"))) {
                return (Map<String, Object>) o;
            }
        }
        throw new AssertionError(key);
    }

    static String digestAfter(UnaryOperator<Map<String, Object>> change) throws IOException {
        return read(change.apply(mutable(raw()))).value().digest().wire();
    }

    // ---- compatibility

    @Test
    void documentsWithoutExtensionsKeepTheirReleaseCandidateEncodingAndDigest() throws IOException {
        SourceManifest orrKel = SourceSnapshot.load(FIXTURE.getParent().getParent().resolve("lit002/orr-kel")).value().manifest();
        assertFalse(orrKel.hasExtensions());
        assertEquals(SourceManifest.SCHEMA, orrKel.encoding());
        assertEquals(ORR_KEL_DIGEST, orrKel.digest().wire(), "the digest recorded by the 002 fixture still holds");
        assertEquals(orrKel.digest(), orrKel.legacyDigest());
        SourceManifest draft = ScopeFixtures.draft().manifest();
        assertEquals(SourceManifest.SCHEMA, draft.toCanonical().get("schema"));
        assertEquals(0, draft.extensionCount());
    }

    @Test
    void theReleaseCandidateDigestIsReproducedExactlyAndNeverReusedForTheNewEncoding() throws IOException {
        SourceManifest m = fixture();
        assertEquals(HANDOFF_DIGEST, m.legacyDigest().wire());
        assertEquals(SourceManifest.SCHEMA_V2, m.encoding());
        assertTrue(m.digest().wire().startsWith("sha256:manifest.v2:"), "a new encoding gets a new digest domain");
        assertNotEquals(m.legacyDigest(), m.digest());
    }

    // ---- lossless retention

    @Test
    @SuppressWarnings("unchecked")
    void everyJsonTypeIsKeptExactly() throws IOException {
        SourceManifest m = fixture();
        Map<String, Object> shelf = (Map<String, Object>) m.extensions().get("x-shelf");
        assertEquals("teal", shelf.get("colour"));
        assertEquals(Arrays.asList("ferry", null, false, "", "b", "a"), shelf.get("tags"), "array order, null, false, empty");
        assertEquals(Map.of(), shelf.get("empty"));
        assertTrue(shelf.containsKey("nothing") && shelf.get("nothing") == null, "a null member is not an absent one");
        ManifestItem c1 = m.item("book/c1");
        assertEquals(List.of(0L, -1L, CanonicalJson.MAX_SAFE_INTEGER, -CanonicalJson.MAX_SAFE_INTEGER), c1.extensions().get("x-numbers"));
        assertEquals("Ferry · Паром · مِعْدِيَة · 渡し船 · ⛴️ · e\u0301", c1.extensions().get("x-scripts"));
        assertEquals("precomposed key (U+00E9)", c1.extensions().get("\u00e9tat"));
        assertEquals("decomposed key (e + U+0301)", c1.extensions().get("e\u0301tat"), "keys equal only after normalisation stay apart");
        assertEquals(Map.of("pass", 2L, "done", true, "flags", Arrays.asList(false, null, 0L)), m.item("book/c2").extensions().get("x-review"));
        assertEquals("c1.txt", c1.file());
        assertThrows(UnsupportedOperationException.class, () -> m.extensions().put("x", 1L));
        assertThrows(UnsupportedOperationException.class, () -> ((List<Object>) shelf.get("tags")).add("x"));
    }

    @Test
    void theExchangedFormRoundTripsByteForByteAndThroughASourceDirectory(@TempDir Path dir) throws IOException {
        SourceManifest m = fixture();
        byte[] doc = CanonicalJson.write(m.toDocument());
        SourceManifest back = readBytes(doc).value();
        assertEquals(m, back);
        assertEquals(m.digest(), back.digest());
        assertArrayEquals(doc, CanonicalJson.write(back.toDocument()), "export is idempotent");
        Files.write(dir.resolve("manifest.json"), doc);
        Files.copy(FIXTURE.resolve("c1.txt"), dir.resolve("c1.txt"));
        Files.copy(FIXTURE.resolve("c2.txt"), dir.resolve("c2.txt"));
        SourceSnapshot again = SourceSnapshot.load(dir).value();
        assertEquals(m, again.manifest());
        assertArrayEquals(Files.readAllBytes(FIXTURE.resolve("c1.txt")), again.content(m.item("book/c1").content()));
        assertTrue(new String(doc, StandardCharsets.UTF_8).contains("\"file\":\"c1.txt\""));
        assertFalse(CanonicalJson.writeString(m.toCanonical()).contains("\"file\""), "the locator is not integrity input");
    }

    // ---- integrity input

    @Test
    @SuppressWarnings("unchecked")
    void everyRetainedValueIsIntegrityInputButMemberOrderAndLayoutAreNot() throws IOException {
        String base = fixture().digest().wire();
        Map<String, UnaryOperator<Map<String, Object>>> changes = new LinkedHashMap<>();
        changes.put("root string", d -> { ((Map<String, Object>) d.get("x-shelf")).put("colour", "amber"); return d; });
        changes.put("root null to empty string", d -> { ((Map<String, Object>) d.get("x-shelf")).put("nothing", ""); return d; });
        changes.put("array false to true", d -> { ((List<Object>) ((Map<String, Object>) d.get("x-shelf")).get("tags")).set(2, true); return d; });
        changes.put("array order", d -> { Collections.reverse((List<Object>) ((Map<String, Object>) d.get("x-shelf")).get("tags")); return d; });
        changes.put("empty object gains a member", d -> { ((Map<String, Object>) d.get("x-shelf")).put("empty", Map.of("a", 1L)); return d; });
        changes.put("nested item integer", d -> { ((Map<String, Object>) item(d, "book/c2").get("x-review")).put("pass", 3L); return d; });
        changes.put("nested null to false", d -> { ((List<Object>) ((Map<String, Object>) item(d, "book/c2").get("x-review")).get("flags")).set(1, false); return d; });
        changes.put("hidden canary", d -> { item(d, "book/c1").put("x-private-note", "EXT-CANARY-5Q: the lantern keeper lives"); return d; });
        changes.put("swap the two normalisation-equal keys", d -> {
            Map<String, Object> i = item(d, "book/c1");
            Object a = i.get("\u00e9tat");
            i.put("\u00e9tat", i.get("e\u0301tat"));
            i.put("e\u0301tat", a);
            return d;
        });
        changes.put("one more member", d -> { d.put("x-added", List.of()); return d; });
        changes.put("one member fewer", d -> { item(d, "book/c1").remove("x-numbers"); return d; });
        changes.put("largest integer", d -> { ((List<Object>) item(d, "book/c1").get("x-numbers")).set(2, CanonicalJson.MAX_SAFE_INTEGER - 1); return d; });
        List<String> seen = new ArrayList<>(List.of(base));
        for (Map.Entry<String, UnaryOperator<Map<String, Object>>> c : changes.entrySet()) {
            String d = digestAfter(c.getValue());
            assertFalse(seen.contains(d), c.getKey() + " changes the manifest digest");
            seen.add(d);
        }
        // Reordering every object's members, at every level, and pretty or compact layout change nothing.
        Map<String, Object> reversed = reverse(raw());
        assertEquals(base, readBytes(Json.write(reversed).getBytes(StandardCharsets.UTF_8)).value().digest().wire());
        assertEquals(base, readBytes(CanonicalJson.write(raw())).value().digest().wire());
        // Item order is the author's and is kept and exported, but is not integrity input.
        SourceManifest m = fixture();
        assertEquals(List.of("book/c2", "book/c1"), m.items().stream().map(ManifestItem::key).toList());
        assertEquals(base, digestAfter(d -> { Collections.reverse((List<Object>) d.get("items")); return d; }));
        assertEquals("book/c2", ((Map<String, Object>) ((List<Object>) m.toDocument().get("items")).getFirst()).get("key"));
        assertEquals("book/c1", ((Map<String, Object>) ((List<Object>) m.toCanonical().get("items")).getFirst()).get("key"));
        // The locator is not integrity input: moving a file changes no digest.
        assertEquals(base, digestAfter(d -> { item(d, "book/c1").put("file", "moved/c1.txt"); return d; }));
    }

    @SuppressWarnings("unchecked")
    static <T> T reverse(Object v) {
        return (T) switch (v) {
            case Map<?, ?> m -> {
                List<Map.Entry<?, ?>> es = new ArrayList<>(m.entrySet());
                Collections.reverse(es);
                Map<String, Object> o = new LinkedHashMap<>();
                es.forEach(e -> o.put((String) e.getKey(), reverse(e.getValue())));
                yield o;
            }
            case List<?> l -> l.stream().map(ManifestExtensionsTest::reverse).toList();
            case null -> null;
            default -> v;
        };
    }

    // ---- explicit refusals, without quoting extension content

    @Test
    @SuppressWarnings("unchecked")
    void malformedAndUnsupportedInputIsRefusedExplicitly() throws IOException {
        String text = Files.readString(FIXTURE.resolve("manifest.json"), StandardCharsets.UTF_8);
        Map<String, byte[]> invalid = new LinkedHashMap<>();
        invalid.put("duplicate extension key", text.replace("\"pass\": 2,", "\"pass\": 2, \"pass\": 3,").getBytes(StandardCharsets.UTF_8));
        invalid.put("fraction", text.replace("\"pass\": 2", "\"pass\": 2.5").getBytes(StandardCharsets.UTF_8));
        invalid.put("integer past 2^53 - 1", text.replace("9007199254740991,", "9007199254740992,").getBytes(StandardCharsets.UTF_8));
        byte[] bom = new byte[text.getBytes(StandardCharsets.UTF_8).length + 3];
        bom[0] = (byte) 0xEF;
        bom[1] = (byte) 0xBB;
        bom[2] = (byte) 0xBF;
        System.arraycopy(text.getBytes(StandardCharsets.UTF_8), 0, bom, 3, bom.length - 3);
        invalid.put("byte-order mark", bom);
        byte[] bad = text.getBytes(StandardCharsets.UTF_8).clone();
        int at = text.indexOf("teal");
        bad[at] = (byte) 0xC3;
        bad[at + 1] = (byte) 0x28;
        invalid.put("malformed UTF-8", bad);
        for (Map.Entry<String, byte[]> e : invalid.entrySet()) {
            assertEquals(Status.INVALID_INPUT, assertInstanceOf(Outcome.Refused.class, readBytes(e.getValue()), e.getKey()).status(), e.getKey());
        }
        Map<String, UnaryOperator<Map<String, Object>>> wrongType = new LinkedHashMap<>();
        wrongType.put("provisionalKey as a string", d -> { item(d, "book/c1").put("provisionalKey", "yes"); return d; });
        wrongType.put("gapVisible null", d -> { item(d, "book/c1").put("gapVisible", null); return d; });
        wrongType.put("title as a number", d -> { item(d, "book/c1").put("title", 5L); return d; });
        wrongType.put("title null", d -> { item(d, "book/c1").put("title", null); return d; });
        wrongType.put("ordinal as a string", d -> { item(d, "book/c1").put("ordinals", Map.of("reading", "1")); return d; });
        wrongType.put("parent path with a number", d -> { item(d, "book/c1").put("parentPath", List.of(1L)); return d; });
        wrongType.put("work as a list", d -> { d.put("work", List.of("w")); return d; });
        for (Map.Entry<String, UnaryOperator<Map<String, Object>>> e : wrongType.entrySet()) {
            Outcome.Refused<?> r = assertInstanceOf(Outcome.Refused.class, read(e.getValue().apply(mutable(raw()))), e.getKey());
            assertEquals(Status.INVALID_INPUT, r.status(), e.getKey());
            assertNoExtensionContent(r.reason());
        }
        Map<String, UnaryOperator<Map<String, Object>>> unsupported = new LinkedHashMap<>();
        unsupported.put("root critical", d -> { d.put("critical", List.of("x-shelf")); return d; });
        unsupported.put("item critical", d -> { item(d, "book/c2").put("critical", List.of("x-review")); return d; });
        unsupported.put("critical not a list", d -> { item(d, "book/c2").put("critical", "x-review"); return d; });
        unsupported.put("unknown schema", d -> { d.put("schema", "literarynlp.manifest.v3"); return d; });
        for (Map.Entry<String, UnaryOperator<Map<String, Object>>> e : unsupported.entrySet()) {
            Outcome.Refused<?> r = assertInstanceOf(Outcome.Refused.class, read(e.getValue().apply(mutable(raw()))), e.getKey());
            assertEquals(Status.UNSUPPORTED, r.status(), e.getKey());
        }
        // An empty critical list declares nothing: it is kept like any other member.
        SourceManifest empty = read(((UnaryOperator<Map<String, Object>>) d -> { d.put("critical", List.of()); return d; })
                .apply(mutable(raw()))).value();
        assertEquals(List.of(), empty.extensions().get("critical"));
    }

    @Test
    void theJavaApiValidatesExtensionsTheSameWay() throws IOException {
        ManifestItem c1 = fixture().item("book/c1");
        assertThrows(IllegalArgumentException.class, () -> c1.withExtensions(Map.of("x", 1.5)), "no fractions");
        assertThrows(IllegalArgumentException.class, () -> c1.withExtensions(Map.of("x", 3)), "an Integer is not coerced");
        assertThrows(IllegalArgumentException.class, () -> c1.withExtensions(Map.of("x", CanonicalJson.MAX_SAFE_INTEGER + 1)));
        assertThrows(IllegalArgumentException.class, () -> c1.withExtensions(Map.of("title", "t")), "a defined member");
        assertThrows(IllegalArgumentException.class, () -> c1.withExtensions(Map.of("critical", List.of("x"))));
        assertThrows(IllegalArgumentException.class, () -> c1.withExtensions(Map.of("x", Map.of(1L, "a"))));
        assertThrows(IllegalArgumentException.class, () -> fixture().withExtensions(Map.of("items", List.of())));
        Map<String, Object> source = new LinkedHashMap<>();
        List<Object> list = new ArrayList<>(List.of("a"));
        source.put("x", list);
        ManifestItem copy = c1.withExtensions(source);
        list.add("b");
        assertEquals(List.of("a"), copy.extensions().get("x"), "a deep copy");
    }

    // ---- bounds

    @Test
    void nestingAndSizeStayWithinTheDocumentedLimits() throws IOException {
        // Root object, items array and item object use three of the 64 levels the reader allows.
        assertInstanceOf(Outcome.Complete.class, readBytes(withNested(61)), "61 nested arrays inside an item extension");
        Outcome.Refused<?> deep = assertInstanceOf(Outcome.Refused.class, readBytes(withNested(62)));
        assertEquals(Status.INVALID_INPUT, deep.status());
        assertThrows(IllegalArgumentException.class, () -> fixture().item("book/c1").withExtensions(Map.of("x", nested(64))));
        String big = "a".repeat(4 * 1024 * 1024);
        SourceManifest large = readBytes(withValue("\"" + big + "\"")).value();
        assertEquals(big, large.item("book/c1").extensions().get("x-bound"));
        assertEquals(large, readBytes(CanonicalJson.write(large.toDocument())).value(), "the largest string round-trips");
        assertInstanceOf(Outcome.Refused.class, readBytes(withValue("\"" + big + "a\"")), "one character over 4 Mi");
    }

    static Object nested(int depth) {
        Object v = 1L;
        for (int i = 0; i < depth; i++) {
            v = List.of(v);
        }
        return v;
    }

    static byte[] withNested(int arrays) throws IOException {
        return withValue("[".repeat(arrays) + "1" + "]".repeat(arrays));
    }

    static byte[] withValue(String json) throws IOException {
        String text = Files.readString(FIXTURE.resolve("manifest.json"), StandardCharsets.UTF_8);
        return text.replace("\"x-numbers\":", "\"x-bound\": " + json + ", \"x-numbers\":").getBytes(StandardCharsets.UTF_8);
    }

    // ---- privacy

    @Test
    void extensionsAreNeverProjectedPrintedOrQuoted() throws IOException {
        SourceSnapshot s = SourceSnapshot.load(FIXTURE).value();
        SourceManifest m = s.manifest();
        assertNoExtensionContent(m.toString());
        m.items().forEach(i -> assertNoExtensionContent(i.toString()));
        SourceManifest stripped = new SourceManifest(m.collection(), m.universe(), m.work(), m.edition(), m.branch(),
                m.items().stream().map(i -> i.withExtensions(Map.of())).toList());
        SourceSnapshot plain = s.withManifest(stripped, Map.of());
        for (Scope scope : List.of(Scope.firstReading(m, "book/c1"), Scope.firstReading(m, "book/c2"), Scope.retrospective(m))) {
            Projection with = Projection.project(s, scope).value();
            Projection without = Projection.project(plain, scope).value();
            assertEquals(without.digest(), with.digest(), "a projection does not depend on private extensions");
            assertNoExtensionContent(CanonicalJson.writeString(with.canonical()));
            assertEquals(CanonicalJson.writeString(without.canonical()), CanonicalJson.writeString(with.canonical()));
        }
    }

    @Test
    void aPrivateExtensionChangeLeavesEveryReaderVisibleChannelUnchanged() {
        Workspace base = LeakMatrix.base();
        Map<String, byte[]> before = LeakMatrix.channels(base, 2);
        SourceSnapshot draft = base.sources().get("riverlands");
        SourceManifest m = draft.manifest();
        Map<String, Object> visible = Map.of("x-private-note", CANARY + " visible item", "x-tags", Arrays.asList("a", null, false));
        Map<String, Object> hidden = Map.of("x-private-note", CANARY + " hidden item");
        SourceManifest withExt = m.withExtensions(Map.of("x-shelf", CANARY + " root"))
                .with(m.item("draft/part-1/s1").withExtensions(visible))
                .with(m.item("draft/part-2/s5").withExtensions(hidden));
        SourceManifest changed = withExt.with(withExt.item("draft/part-1/s1").withExtensions(
                Map.of("x-private-note", CANARY + " visible item, changed", "x-tags", List.of())));
        assertNotEquals(withExt.digest(), changed.digest(), "the change is real: it changes the manifest digest");
        for (SourceManifest variant : List.of(withExt, changed)) {
            Map<String, SourceSnapshot> sources = new LinkedHashMap<>(base.sources());
            sources.put("riverlands", draft.withManifest(variant, Map.of()));
            Map<String, byte[]> after = LeakMatrix.channels(new Workspace(sources, base.decisions(), base.answers(),
                    base.profile()), 2);
            assertEquals(before.keySet(), after.keySet());
            for (String channel : before.keySet()) {
                assertArrayEquals(before.get(channel), after.get(channel), channel);
                assertFalse(new String(after.get(channel), StandardCharsets.UTF_8).contains(CANARY), channel);
            }
        }
        // Positive control: a visible change does reach the channels, so the comparison can fail.
        assertFalse(Arrays.equals(before.get("journal"), LeakMatrix.channels(LeakMatrix.visibleChange(), 2).get("journal")));
    }

    static void assertNoExtensionContent(String s) {
        assertFalse(s.contains(CANARY), "no canary");
        for (String n : NAMES) {
            assertFalse(s.contains(n), "no extension name or value: " + HexFormat.of().formatHex(n.getBytes(StandardCharsets.UTF_8)));
        }
    }

    // ---- migration

    @Test
    void aReleaseCandidateRecordingMigratesOnlyWithAVerifiedReceipt() throws IOException {
        SourceManifest m = fixture();
        Projection p = Projection.project(SourceSnapshot.load(FIXTURE).value(), Scope.retrospective(m)).value();
        RecordedReading old = new RecordedReading(new RecordedReading.Reader("recorded-fixture", "1", "RECORDED"), Map.of(),
                true, Map.of("manifest", HANDOFF_DIGEST, "view", "RETROSPECTIVE"), List.of());
        Outcome.Refused<?> stale = assertInstanceOf(Outcome.Refused.class, Assessments.seal(p, old, m));
        assertEquals(Status.STALE, stale.status());
        assertTrue(stale.reason().contains("release-candidate encoding"), "the refusal names the migration");
        ManifestMigration.Receipt receipt = ManifestMigration.verify(m, HANDOFF_DIGEST).value();
        assertEquals(HANDOFF_DIGEST, receipt.from());
        assertEquals(m.digest().wire(), receipt.to());
        assertEquals(m.extensionCount(), receipt.omittedMembers());
        assertEquals("unrecoverable: the recorded digest never covered them; this receipt binds the recording to the values present now",
                receipt.toCanonical().get("omittedValues"));
        assertTrue(ManifestMigration.verifies(receipt, m));
        assertInstanceOf(Outcome.Complete.class, Assessments.seal(p, old, m, receipt));
        assertEquals(Map.of("manifest", HANDOFF_DIGEST, "view", "RETROSPECTIVE"), old.source(), "the recording is not rewritten");
        // A changed extension: the old receipt no longer verifies. The release-candidate digest never covered
        // extension values, so it cannot tell which values the recording saw; a new receipt binds the recording
        // to the values present now, and says so. That is the unrecoverable part, stated, not hidden.
        SourceManifest changed = m.withExtensions(Map.of("x-shelf", "changed"));
        assertFalse(ManifestMigration.verifies(receipt, changed));
        assertInstanceOf(Outcome.Refused.class, Assessments.seal(p, old, changed, receipt));
        ManifestMigration.Receipt rebound = ManifestMigration.verify(changed, HANDOFF_DIGEST).value();
        assertEquals(changed.digest().wire(), rebound.to());
        assertNotEquals(receipt.digest(), rebound.digest());
        // A change the old digest did cover (a defined member) cannot be migrated at all.
        SourceManifest retitled = m.with(m.item("book/c1").withPrivate("A new title", "", List.of("book")));
        assertEquals(Status.STALE, assertInstanceOf(Outcome.Refused.class, ManifestMigration.verify(retitled, HANDOFF_DIGEST)).status());
        assertInstanceOf(Outcome.Refused.class, Assessments.seal(p, old, retitled, receipt));
        // Nothing to migrate, and an unrelated digest.
        assertEquals(Status.INVALID_INPUT, assertInstanceOf(Outcome.Refused.class, ManifestMigration.verify(m, m.digest().wire())).status());
        assertEquals(Status.STALE, assertInstanceOf(Outcome.Refused.class, ManifestMigration.verify(m, ORR_KEL_DIGEST)).status());
        // A current recording needs no receipt.
        RecordedReading current = new RecordedReading(old.reader(), Map.of(), true,
                Map.of("manifest", m.digest().wire(), "view", "RETROSPECTIVE"), List.of());
        assertInstanceOf(Outcome.Complete.class, Assessments.seal(p, current, m));
        assertEquals(receipt.digest(), ManifestMigration.verify(m, HANDOFF_DIGEST).value().digest(), "receipts are deterministic");
    }

    @Test
    void readingNeverChangesTheSourceDirectory() throws IOException {
        Map<String, String> before = hashes(FIXTURE);
        SourceManifest m = fixture();
        CanonicalJson.write(m.toDocument());
        ManifestMigration.verify(m, HANDOFF_DIGEST);
        assertEquals(before, hashes(FIXTURE));
    }

    static Map<String, String> hashes(Path dir) throws IOException {
        Map<String, String> out = new TreeMap<>();
        try (var files = Files.list(dir)) {
            for (Path f : files.toList()) {
                out.put(f.getFileName().toString(), HexFormat.of().formatHex(
                        org.dynamisengine.literarynlp.source.Digests.newDigest().digest(Files.readAllBytes(f))));
            }
        }
        return out;
    }
}
