package org.dynamisengine.literarynlp.scope;

import static org.dynamisengine.literarynlp.scope.ScopeFixtures.CANARY_LATER;
import static org.dynamisengine.literarynlp.scope.ScopeFixtures.CANARY_NOTE;
import static org.dynamisengine.literarynlp.scope.ScopeFixtures.CANARY_TITLE;
import static org.dynamisengine.literarynlp.scope.ScopeFixtures.CANARY_WITHHELD;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.dynamisengine.literarynlp.analysis.Analysis;
import org.dynamisengine.literarynlp.analysis.Analyzer;
import org.dynamisengine.literarynlp.cast.Mention;
import org.dynamisengine.literarynlp.contract.CanonicalJson;
import org.dynamisengine.literarynlp.contract.Outcome;
import org.dynamisengine.literarynlp.contract.Status;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.source.BookJson;
import org.dynamisengine.literarynlp.span.ItemSpan;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** SRC-01, K4, K6, EPI-03: manifest, scope and the physically scoped projection (Q03, Q09 coverage). */
class ProjectionTest {

    private static Projection firstReading(SourceSnapshot s, String through) {
        return Projection.project(s, Scope.firstReading(s.manifest(), through)).value();
    }

    private static String visible(Projection p) {
        return CanonicalJson.writeString(p.canonical()) + BookJson.write(p.toBook());
    }

    @Test
    void aFirstReadingSeesVisibleProseAndAPermittedGapOnly() {
        Projection p = firstReading(ScopeFixtures.draft(), "draft/part-1/s3");
        assertEquals(2, p.items().size());
        assertEquals(List.of(Projection.GapKind.PLANNED), p.gaps().stream().map(Projection.Gap::kind).toList());
        assertEquals(p.items().getFirst().id(), p.gaps().getFirst().after());
        assertTrue(p.coverage().complete());
        String out = visible(p);
        for (String hidden : List.of(CANARY_NOTE, CANARY_WITHHELD, CANARY_TITLE, CANARY_LATER, "draft/", "Title of",
                "ferry-series", "sister")) {
            assertFalse(out.contains(hidden), hidden);
        }
        assertTrue(out.contains("Wren Hollis found the ferry rope"));
        assertEquals("", p.toBook().title());
    }

    @Test
    void hiddenChangesLeaveTheProjectionByteIdenticalAndVisibleChangesDoNot() {
        SourceSnapshot base = ScopeFixtures.draft();
        String ref = visible(firstReading(base, "draft/part-1/s3"));
        Map<String, SourceSnapshot> hidden = Map.of(
                "withheld text", ScopeFixtures.draft(ScopeFixtures.S1, ScopeFixtures.S3, ScopeFixtures.NOTE, "other", ScopeFixtures.S5, CANARY_TITLE),
                "later text", ScopeFixtures.draft(ScopeFixtures.S1, ScopeFixtures.S3, ScopeFixtures.NOTE, ScopeFixtures.WITHHELD, "Changed ending.", CANARY_TITLE),
                "private note", ScopeFixtures.draft(ScopeFixtures.S1, ScopeFixtures.S3, "Different note.", ScopeFixtures.WITHHELD, ScopeFixtures.S5, CANARY_TITLE),
                "gap title", ScopeFixtures.draft(ScopeFixtures.S1, ScopeFixtures.S3, ScopeFixtures.NOTE, ScopeFixtures.WITHHELD, ScopeFixtures.S5, "New title"),
                "appended item", base.withManifest(base.manifest().with(ScopeFixtures.prose("draft/part-3/s6", 60, "Epilogue.")),
                        Map.of("s6", ScopeFixtures.utf8("Epilogue."))),
                "deleted later item", base.withManifest(base.manifest().without("draft/part-2/s5"), Map.of()),
                "renamed later item", base.withManifest(base.manifest().without("draft/part-2/s5")
                        .with(ScopeFixtures.prose("draft/part-2/s5-renamed", 50, ScopeFixtures.S5)), Map.of()),
                "private metadata of visible item", base.withManifest(base.manifest().with(base.manifest()
                        .item("draft/part-1/s1").withPrivate("New title", "New synopsis", List.of("moved", "folder"))), Map.of()));
        for (Map.Entry<String, SourceSnapshot> e : hidden.entrySet()) {
            assertEquals(ref, visible(firstReading(e.getValue(), "draft/part-1/s3")), e.getKey());
        }
        SourceSnapshot visibleEdit = base.withItemText("draft/part-1/s1", ScopeFixtures.utf8(ScopeFixtures.S1 + " The wind rose."));
        assertNotEquals(ref, visible(firstReading(visibleEdit, "draft/part-1/s3")), "positive control");
    }

    @Test
    void aFailedMandatoryInputCannotYieldCompleteCoverage() {
        SourceSnapshot base = ScopeFixtures.draft();
        ManifestItem s3 = base.manifest().item("draft/part-1/s3");
        SourceSnapshot failed = base.withManifest(base.manifest().with(s3.withStates(Composition.WRITTEN,
                Authorization.INCLUDED, Processing.FAILED, false)), Map.of());
        Outcome<Projection> o = Projection.project(failed, Scope.firstReading(failed.manifest(), "draft/part-1/s3"));
        assertEquals("PARTIAL", o.kind());
        assertFalse(o.value().coverage().complete());
        assertEquals(1, o.value().coverage().unavailable().size());
        assertEquals(1, o.value().items().size());
        SourceSnapshot missing = SourceSnapshot.of(base.manifest(), Map.of()).value();
        assertEquals("PARTIAL", Projection.project(missing, Scope.firstReading(base.manifest(), "draft/part-1/s3")).kind());
        byte[] bad = {'O', 'k', (byte) 0xC3, 0x28};
        SourceSnapshot malformed = base.withItemText("draft/part-1/s3", bad);
        Outcome<Projection> m = Projection.project(malformed, Scope.firstReading(malformed.manifest(), "draft/part-1/s3"));
        assertEquals("PARTIAL", m.kind(), "malformed bytes are never decoded with replacement");
    }

    @Test
    void plannedAbsenceIsNotAFailureAndWithheldItemsAreInvisible() {
        SourceSnapshot s = ScopeFixtures.draft();
        Projection whole = Projection.project(s, Scope.retrospective(s.manifest())).value();
        assertTrue(whole.coverage().complete());
        assertEquals(3, whole.items().size(), "s1, s3, s5; the withheld scene and the note are invisible");
        assertFalse(visible(whole).contains(CANARY_WITHHELD));
        Scope.Policy marked = new Scope.Policy(Set.of(ContentRole.PROSE), true, true);
        Scope s2 = new Scope("riverlands", "ferry-book-1", "draft-3", "main", "reading", null, Scope.View.RETROSPECTIVE,
                Scope.Audience.AUTHOR, marked);
        assertEquals(1, Projection.project(s, s2).value().gaps().size(), "withheld item has no permitted gap marker");
        Scope publicScope = Scope.retrospective(s.manifest()).forAudience(Scope.Audience.PUBLIC);
        assertEquals(0, Projection.project(s, publicScope).value().gaps().size(), "public readers see no gaps");
    }

    @Test
    void restrictedAudiencesCannotTellWithheldFromAbsent() {
        SourceSnapshot s = ScopeFixtures.draft();
        Scope atWithheld = Scope.firstReading(s.manifest(), "draft/part-2/s4");
        assertEquals(Status.OUT_OF_SCOPE, ((Outcome.Refused<Projection>) Projection.project(s, atWithheld)).status());
        Outcome.Refused<Projection> r1 = (Outcome.Refused<Projection>) Projection.project(s,
                atWithheld.forAudience(Scope.Audience.READER));
        Outcome.Refused<Projection> r2 = (Outcome.Refused<Projection>) Projection.project(s,
                atWithheld.through("no-such-item").forAudience(Scope.Audience.READER));
        assertEquals(r1, r2, "same status and reason");
        assertEquals(Status.NO_MATCH, r1.status());
    }

    @Test
    void theAuthorViewCanIncludeNotesAndWithheldItems() {
        SourceSnapshot s = ScopeFixtures.draft();
        Scope author = new Scope("riverlands", "ferry-book-1", "draft-3", "main", "reading", null, Scope.View.AUTHOR,
                Scope.Audience.AUTHOR, new Scope.Policy(Set.of(ContentRole.PROSE, ContentRole.NOTE), true, false));
        Projection p = Projection.project(s, author).value();
        assertEquals(5, p.items().size());
        assertTrue(visible(p).contains(CANARY_NOTE));
        assertEquals(Status.NO_MATCH, ((Outcome.Refused<Projection>) Projection.project(s,
                author.forAudience(Scope.Audience.READER))).status());
    }

    @Test
    void movesChangeOrderButNotIdentityAndSequencesAreIndependent() {
        SourceSnapshot s = ScopeFixtures.draft();
        Projection before = Projection.project(s, Scope.retrospective(s.manifest())).value();
        SourceManifest moved = s.manifest().with(s.manifest().item("draft/part-1/s3").withOrdinal("reading", 5));
        Projection after = Projection.project(s.withManifest(moved, Map.of()), Scope.retrospective(moved)).value();
        assertEquals(before.items().get(1).id(), after.items().get(0).id());
        assertEquals(before.items().get(1).text().revision(), after.items().get(0).text().revision());
        Scope publication = new Scope("riverlands", "ferry-book-1", "draft-3", "main", "publication", null,
                Scope.View.RETROSPECTIVE, Scope.Audience.AUTHOR, Scope.Policy.DEFAULT);
        assertEquals(before.itemIds(), Projection.project(s.withManifest(moved, Map.of()), publication).value().itemIds(),
                "the publication sequence is unaffected by a reading-order move");
    }

    @Test
    void manifestsRejectDuplicatesAndInconsistentStates() {
        ManifestItem a = ScopeFixtures.prose("a", 1, "A.");
        ManifestItem a2 = ScopeFixtures.prose("a", 2, "B.");
        ManifestItem b = ScopeFixtures.prose("b", 1, "C.");
        assertThrows(IllegalArgumentException.class, () -> new SourceManifest("c", "u", "w", "e", "main", List.of(a, a2)));
        assertThrows(IllegalArgumentException.class, () -> new SourceManifest("c", "u", "w", "e", "main", List.of(a, b)));
        assertThrows(IllegalArgumentException.class, () -> a.withStates(Composition.WRITTEN, Authorization.INCLUDED,
                Processing.READ, false).withContent(null));
        assertThrows(IllegalArgumentException.class, () -> ScopeFixtures.prose("../escape", 1, "x"));
        assertEquals(Status.UNSUPPORTED, ((Outcome.Refused<SourceManifest>) SourceManifest.fromCanonical(
                Map.of("schema", "literarynlp.manifest.v9"))).status());
    }

    @Test
    void everyAnalysisCitationMapsToVerifiedItemBytes() {
        Projection p = firstReading(ScopeFixtures.draft(), "draft/part-1/s3");
        org.dynamisengine.literarynlp.source.Book book = p.toBook();
        Analysis a = Analyzer.analyze(book);
        int checked = 0;
        for (Mention m : a.cast().mentions()) {
            var c = org.dynamisengine.literarynlp.source.Citations.of(book, m.paragraphId(), m.start(), m.end());
            ItemSpan span = p.span(c);
            String text = span.verify(p.item(span.item()).text(), true).value();
            assertEquals(m.text(), text);
            checked++;
        }
        assertTrue(checked > 5);
    }

    @Test
    void sourceDirectoriesLoadByteExactlyAndConfinePaths(@TempDir Path dir) throws IOException {
        SourceSnapshot s = ScopeFixtures.draft();
        Map<String, Object> m = new java.util.LinkedHashMap<>(s.manifest().toCanonical());
        List<Object> items = new java.util.ArrayList<>();
        for (Object o : (List<?>) m.get("items")) {
            @SuppressWarnings("unchecked")
            Map<String, Object> im = new java.util.LinkedHashMap<>((Map<String, Object>) o);
            if (im.containsKey("content")) {
                String file = im.get("key").toString().replace('/', '_') + ".txt";
                Files.write(dir.resolve(file), s.content(org.dynamisengine.literarynlp.contract.TypedDigest.parse(
                        (String) im.get("content"))));
                im.put("file", file);
            }
            items.add(im);
        }
        m.put("items", items);
        Files.writeString(dir.resolve("manifest.json"), Json.writePretty(m), StandardCharsets.UTF_8);
        SourceSnapshot loaded = SourceSnapshot.load(dir).value();
        assertEquals(visible(firstReading(s, "draft/part-1/s3")), visible(firstReading(loaded, "draft/part-1/s3")));
        @SuppressWarnings("unchecked")
        Map<String, Object> first = (Map<String, Object>) items.getFirst();
        first.put("file", "../outside.txt");
        Files.writeString(dir.resolve("manifest.json"), Json.writePretty(m), StandardCharsets.UTF_8);
        assertEquals(Status.INVALID_INPUT, ((Outcome.Refused<SourceSnapshot>) SourceSnapshot.load(dir)).status());
    }
}
