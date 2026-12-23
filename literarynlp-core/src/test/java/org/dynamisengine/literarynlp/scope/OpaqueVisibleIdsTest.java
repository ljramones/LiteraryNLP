package org.dynamisengine.literarynlp.scope;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.dynamisengine.literarynlp.contract.DigestDomain;
import org.dynamisengine.literarynlp.contract.TypedDigest;
import org.junit.jupiter.api.Test;

/**
 * F5 (LIT-002A): the IDs a reader sees are opaque and derive from visible inputs only. They do not spell the
 * logical key, a file path or a position, and they do not change when hidden items, private manifest
 * extensions, file locators or the full manifest digest change. Distinct keys give distinct IDs.
 */
class OpaqueVisibleIdsTest {

    private static SourceSnapshot snapshot(List<String> keys, Map<String, Object> rootExtension, boolean hiddenSuffix) {
        List<ManifestItem> items = new ArrayList<>();
        Map<String, byte[]> bytes = new LinkedHashMap<>();
        long ordinal = 0;
        List<String> all = new ArrayList<>(keys);
        if (hiddenSuffix) {
            all.add("secret-epilogue");
        }
        for (String k : all) {
            byte[] b = ("Text of " + k + ".\n").getBytes(StandardCharsets.UTF_8);
            bytes.put(k, b);
            ManifestItem it = ManifestItem.prose(k, ++ordinal, TypedDigest.of(DigestDomain.ITEM_CONTENT, b))
                    .withFile("private/drafts/" + k + ".txt");
            if (k.equals("secret-epilogue")) {
                it = it.withExtensions(Map.of("x-note", "the keeper drowns"));
            }
            items.add(it);
        }
        SourceManifest m = new SourceManifest("u", "w", "novel", "draft", "main", items).withExtensions(rootExtension);
        return SourceSnapshot.ofTexts(m, bytes);
    }

    private static List<String> visibleIds(SourceSnapshot s, String boundary) {
        return Projection.project(s, Scope.firstReading(s.manifest(), boundary)).value().itemIds();
    }

    @Test
    void visibleIdsAreOpaqueAndDependOnVisibleInputsOnly() {
        List<String> keys = List.of("ch1-the-mill", "ch2-the-ferry", "ch3-the-rope");
        SourceSnapshot plain = snapshot(keys, Map.of(), false);
        SourceSnapshot hidden = snapshot(keys, Map.of("x-plan", "Kel lies"), true);
        assertNotEquals(plain.manifest().digest(), hidden.manifest().digest(), "the full input differs");
        List<String> a = visibleIds(plain, "ch2-the-ferry");
        List<String> b = visibleIds(hidden, "ch2-the-ferry");
        assertEquals(a, b, "hidden items, extensions, locators and the full digest change no visible ID");
        assertEquals(2, a.size());
        for (String id : a) {
            // A fixed prefix and 16 hex digits: no key, title, path or ordinal can be spelled in it.
            assertTrue(id.matches("i[0-9a-f]{16}"), id);
        }
        assertEquals(a.size(), a.stream().distinct().count(), "distinct keys, distinct IDs");
        // Position is not identity: the same key keeps its ID when an earlier item is inserted.
        SourceSnapshot inserted = snapshot(List.of("ch0-prologue", "ch1-the-mill", "ch2-the-ferry", "ch3-the-rope"),
                Map.of(), false);
        List<String> c = visibleIds(inserted, "ch2-the-ferry");
        assertEquals(a, c.subList(1, 3));
    }
}
