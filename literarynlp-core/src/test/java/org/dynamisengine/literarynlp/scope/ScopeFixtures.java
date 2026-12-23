package org.dynamisengine.literarynlp.scope;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.dynamisengine.literarynlp.contract.DigestDomain;
import org.dynamisengine.literarynlp.contract.TypedDigest;

/** An invented binder-like draft used by scope, provider and leak tests. */
public final class ScopeFixtures {
    /** Planted in hidden material; must never appear in visible output. */
    public static final String CANARY_NOTE = "CANARY-NOTE-7Q";
    /** Planted in a withheld item. */
    public static final String CANARY_WITHHELD = "CANARY-WITHHELD-3K";
    /** Planted in the private title of a planned gap. */
    public static final String CANARY_TITLE = "CANARY-TITLE-9Z";
    /** Planted in later prose. */
    public static final String CANARY_LATER = "CANARY-LATER-5M";

    public static final String S1 = "Wren Hollis found the ferry rope cut at dawn. Ada Fenn watched from the bank.\n"
            + "\"Who did this?\" Wren asked.\n\"I saw nothing,\" said Ada.";
    public static final String S3 = "At noon Ada returned with a lantern. Wren showed her the frayed end.\n"
            + "\"Someone wanted us stranded,\" Wren said.\n"
            + "Tam Rook and Tam Gully came down the path together. Tam waved at the ferry.";
    public static final String NOTE = "Author note: " + CANARY_NOTE + " Ada cut the rope herself.";
    public static final String WITHHELD = "A withheld scene. " + CANARY_WITHHELD + " Ada confesses.";
    public static final String S5 = "Later, Ada admitted it. " + CANARY_LATER;

    private ScopeFixtures() {
    }

    /** The draft: s1, an excluded note, a planned gap, s3, a withheld scene, then later prose s5. */
    public static SourceSnapshot draft() {
        return draft(S1, S3, NOTE, WITHHELD, S5, CANARY_TITLE);
    }

    /** The draft with every part replaceable. */
    public static SourceSnapshot draft(String s1, String s3, String note, String withheld, String s5, String gapTitle) {
        Map<String, byte[]> texts = new LinkedHashMap<>();
        texts.put("s1", utf8(s1));
        texts.put("n1", utf8(note));
        texts.put("s3", utf8(s3));
        texts.put("s4", utf8(withheld));
        texts.put("s5", utf8(s5));
        List<ManifestItem> items = List.of(
                prose("draft/part-1/s1", 10, s1),
                new ManifestItem("draft/notes/n1", false, List.of("notes"), Map.of("reading", 15L), ContentRole.NOTE, "en",
                        Composition.WRITTEN, Authorization.INCLUDED, Processing.READ, false, digest(note), "Note", ""),
                new ManifestItem("draft/part-1/s2", false, List.of("draft", "part-1"), Map.of("reading", 20L),
                        ContentRole.PROSE, "en", Composition.PLANNED, Authorization.INCLUDED, Processing.PENDING, true,
                        null, gapTitle, "Ada's sister arrives " + gapTitle),
                prose("draft/part-1/s3", 30, s3),
                new ManifestItem("draft/part-2/s4", false, List.of("draft", "part-2"), Map.of("reading", 40L),
                        ContentRole.PROSE, "en", Composition.WRITTEN, Authorization.WITHHELD, Processing.READ, false,
                        digest(withheld), "Confession", ""),
                prose("draft/part-2/s5", 50, s5));
        SourceManifest m = new SourceManifest("ferry-series", "riverlands", "ferry-book-1", "draft-3", "main", items);
        return SourceSnapshot.ofTexts(m, texts);
    }

    static ManifestItem prose(String key, long ordinal, String text) {
        return new ManifestItem(key, false, List.of("draft"), Map.of("reading", ordinal, "publication", ordinal),
                ContentRole.PROSE, "en", Composition.WRITTEN, Authorization.INCLUDED, Processing.READ, false, digest(text),
                "Title of " + key, "");
    }

    /** UTF-8 bytes. */
    public static byte[] utf8(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    /** Item content digest. */
    public static TypedDigest digest(String s) {
        return TypedDigest.of(DigestDomain.ITEM_CONTENT, utf8(s));
    }
}
