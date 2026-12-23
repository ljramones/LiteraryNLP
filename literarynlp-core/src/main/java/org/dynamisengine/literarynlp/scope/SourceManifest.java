package org.dynamisengine.literarynlp.scope;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import org.dynamisengine.literarynlp.contract.Critical;
import org.dynamisengine.literarynlp.contract.DigestDomain;
import org.dynamisengine.literarynlp.contract.Outcome;
import org.dynamisengine.literarynlp.contract.Status;
import org.dynamisengine.literarynlp.contract.TypedDigest;

/**
 * SRC-01 manifest: collection, universe, work, edition and branch, then the items. Item keys are
 * unique; ordinals are unique within each sequence. Duplicate text at two positions is two items.
 * Continuity is never inferred from matching content digests.
 *
 * @param collection collection (a series or shelf)
 * @param universe   fictional universe (world)
 * @param work       work key
 * @param edition    edition key
 * @param branch     revision branch
 * <p>Encoding (F1, LIT-002A). Members this version does not define are extensions. They are kept with
 * their exact JSON values, covered by the integrity input and private: no projection, public ID or
 * reader channel derives from them. A manifest without extensions has exactly the 0.2.0 release-candidate
 * canonical form ({@value #SCHEMA}) and digest ({@code manifest.v1}). A manifest with extensions is
 * encoded as {@value #SCHEMA_V2} and digested in the {@code manifest.v2} domain, because the release
 * candidate's {@code manifest.v1} digest of the same document omitted them ({@link #legacyDigest()};
 * {@link ManifestMigration} verifies a recording made against it).
 *
 * @param items      items in any order; the order is kept (and exported) but is not integrity input
 * @param extensions optional root members this version does not define (private)
 */
public record SourceManifest(String collection, String universe, String work, String edition, String branch,
                             List<ManifestItem> items, Map<String, Object> extensions) {

    /** Schema of a manifest without extensions (unchanged since the 0.2.0 release candidate). */
    public static final String SCHEMA = "literarynlp.manifest.v1";
    /** Schema of a manifest whose canonical form carries extension members. */
    public static final String SCHEMA_V2 = "literarynlp.manifest.v2";
    /** Root member names this version defines; every other root member is an extension. */
    public static final Set<String> MEMBERS = Set.of("schema", "collection", "universe", "work", "edition", "branch",
            "items");
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]{0,63}");

    /** A manifest without root extensions (the 0.2.0 release-candidate shape). */
    public SourceManifest(String collection, String universe, String work, String edition, String branch,
                          List<ManifestItem> items) {
        this(collection, universe, work, edition, branch, items, Map.of());
    }

    /** Validates names, unique keys and unique ordinals. */
    public SourceManifest {
        for (String n : new String[] {collection, universe, work, edition, branch}) {
            if (n == null || !NAME.matcher(n).matches()) {
                throw new IllegalArgumentException("manifest names must be 1-64 characters of [A-Za-z0-9._-]");
            }
        }
        items = List.copyOf(items);
        Set<String> keys = new HashSet<>();
        Map<String, Set<Long>> seen = new HashMap<>();
        for (ManifestItem i : items) {
            if (!keys.add(i.key())) {
                throw new IllegalArgumentException("duplicate item key " + i.key());
            }
            for (Map.Entry<String, Long> o : i.ordinals().entrySet()) {
                if (!seen.computeIfAbsent(o.getKey(), k -> new HashSet<>()).add(o.getValue())) {
                    throw new IllegalArgumentException("duplicate ordinal " + o.getValue() + " in sequence " + o.getKey());
                }
            }
        }
        extensions = Extensions.of(extensions, MEMBERS, "manifest");
    }

    /** The item with a key, or null. */
    public ManifestItem item(String key) {
        for (ManifestItem i : items) {
            if (i.key().equals(key)) {
                return i;
            }
        }
        return null;
    }

    /** A copy with one item replaced (matched by key) or appended. */
    public SourceManifest with(ManifestItem item) {
        List<ManifestItem> out = new ArrayList<>();
        boolean replaced = false;
        for (ManifestItem i : items) {
            if (i.key().equals(item.key())) {
                out.add(item);
                replaced = true;
            } else {
                out.add(i);
            }
        }
        if (!replaced) {
            out.add(item);
        }
        return new SourceManifest(collection, universe, work, edition, branch, out, extensions);
    }

    /** A copy without the item with this key. */
    public SourceManifest without(String key) {
        return new SourceManifest(collection, universe, work, edition, branch,
                items.stream().filter(i -> !i.key().equals(key)).toList(), extensions);
    }

    /** A copy with other root extension members (validated and deep-copied). */
    public SourceManifest withExtensions(Map<String, Object> newExtensions) {
        return new SourceManifest(collection, universe, work, edition, branch, items, newExtensions);
    }

    /** True when the manifest or any item carries an extension member. */
    public boolean hasExtensions() {
        return !extensions.isEmpty() || items.stream().anyMatch(i -> !i.extensions().isEmpty());
    }

    /** Number of extension values held at the root and in items, nested members and elements included. */
    public long extensionCount() {
        long n = 0;
        for (Map.Entry<String, Object> e : extensions.entrySet()) {
            n += 1 + Extensions.size(e.getValue());
        }
        for (ManifestItem i : items) {
            for (Map.Entry<String, Object> e : i.extensions().entrySet()) {
                n += 1 + Extensions.size(e.getValue());
            }
        }
        return n;
    }

    /** The schema of this manifest's canonical form: {@value #SCHEMA}, or {@value #SCHEMA_V2} with extensions. */
    public String encoding() {
        return hasExtensions() ? SCHEMA_V2 : SCHEMA;
    }

    /** Canonical form (the integrity input), items sorted by key, extensions included, file locators left out. */
    public Map<String, Object> toCanonical() {
        return canonical(true, false);
    }

    /**
     * The exchanged form, as a source directory's {@code manifest.json} stores it: the canonical members
     * plus each item's file locator, with the items in this manifest's own order (the canonical form sorts
     * them by key). Reading it back gives an equal manifest; its bytes are K1 canonical JSON.
     */
    public Map<String, Object> toDocument() {
        return canonical(true, true);
    }

    private Map<String, Object> canonical(boolean withExtensions, boolean document) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("schema", withExtensions ? encoding() : SCHEMA);
        m.put("collection", collection);
        m.put("universe", universe);
        m.put("work", work);
        m.put("edition", edition);
        m.put("branch", branch);
        List<Object> list = new ArrayList<>();
        (document ? items.stream() : items.stream().sorted((a, b) -> a.key().compareTo(b.key())))
                .forEach(i -> list.add(i.canonical(withExtensions, document)));
        m.put("items", list);
        if (withExtensions) {
            m.putAll(extensions);
        }
        return m;
    }

    /**
     * K2 digest of the canonical manifest (author-side; never shown to a reader): {@code manifest.v1}
     * without extensions, {@code manifest.v2} with them.
     */
    public TypedDigest digest() {
        return TypedDigest.ofCanonical(hasExtensions() ? DigestDomain.MANIFEST_V2 : DigestDomain.MANIFEST, toCanonical());
    }

    /**
     * The digest the 0.2.0 release candidate computed for this manifest: {@code manifest.v1} over the
     * canonical form with every extension member omitted. Equal to {@link #digest()} when there are no
     * extensions. It does not cover extension values; use it only to verify an old recording.
     */
    public TypedDigest legacyDigest() {
        return TypedDigest.ofCanonical(DigestDomain.MANIFEST, canonical(false, false));
    }

    /** Public members only: extension values and item private metadata are withheld. */
    @Override
    public String toString() {
        return "SourceManifest[" + collection + "/" + universe + "/" + work + "/" + edition + "/" + branch + ", items="
                + items.size() + ", extensions=" + extensionCount() + ", private members withheld]";
    }

    /**
     * Reads a manifest document ({@value #SCHEMA} or {@value #SCHEMA_V2}; member order and whitespace
     * are free), keeping every extension member at the root and item level. Refuses unknown schemas and
     * critical extensions at either level ({@code UNSUPPORTED}), and wrong member types, values outside
     * the canonical model and invalid names ({@code INVALID_INPUT}), without quoting extension content.
     */
    public static Outcome<SourceManifest> fromCanonical(Map<String, Object> m) {
        Object schema = m.get("schema");
        if (!SCHEMA.equals(schema) && !SCHEMA_V2.equals(schema)) {
            return Outcome.refused(Status.UNSUPPORTED, "manifest schema " + schema + " is not " + SCHEMA + " or "
                    + SCHEMA_V2);
        }
        Outcome.Refused<SourceManifest> crit = Critical.check(m, Set.of());
        if (crit != null) {
            return crit;
        }
        try {
            List<ManifestItem> items = new ArrayList<>();
            for (Object o : list(m, "items")) {
                Map<String, Object> im = map(o);
                if (!Critical.unsupported(im, Set.of()).isEmpty()) {
                    return Outcome.refused(Status.UNSUPPORTED, "item " + im.get("key")
                            + " declares an unsupported critical extension");
                }
                items.add(item(im));
            }
            return Outcome.complete(new SourceManifest(str(m, "collection"), str(m, "universe"), str(m, "work"),
                    str(m, "edition"), str(m, "branch"), items, Extensions.unknown(m, MEMBERS, "manifest")));
        } catch (IllegalArgumentException | ClassCastException | NullPointerException e) {
            return Outcome.refused(Status.INVALID_INPUT, "invalid manifest: " + e.getMessage());
        }
    }

    private static ManifestItem item(Map<String, Object> m) {
        Map<String, Long> ordinals = new LinkedHashMap<>();
        for (Map.Entry<String, Object> e : map(m.get("ordinals")).entrySet()) {
            if (!(e.getValue() instanceof Long l)) {
                throw new IllegalArgumentException("an ordinal must be an integer");
            }
            ordinals.put(e.getKey(), l);
        }
        List<String> path = new ArrayList<>();
        for (Object o : m.containsKey("parentPath") ? list(m, "parentPath") : List.of()) {
            if (!(o instanceof String part)) {
                throw new IllegalArgumentException("a parent path holds strings only");
            }
            path.add(part);
        }
        String content = optional(m, "content");
        String key = str(m, "key");
        return new ManifestItem(key, flag(m, "provisionalKey"), path, ordinals,
                str(m, "role"), str(m, "language"), Composition.valueOf(str(m, "composition")),
                Authorization.valueOf(str(m, "authorization")), Processing.valueOf(str(m, "processing")),
                flag(m, "gapVisible"), content == null ? null : TypedDigest.parse(content),
                optional(m, "title"), optional(m, "synopsis"), optional(m, "file"),
                Extensions.unknown(m, ManifestItem.MEMBERS, "item " + key));
    }

    /** An optional boolean member: absent is false; anything but true or false is refused, never coerced. */
    private static boolean flag(Map<String, Object> m, String k) {
        if (!m.containsKey(k)) {
            return false;
        }
        if (m.get(k) instanceof Boolean b) {
            return b;
        }
        throw new IllegalArgumentException(k + " must be true or false");
    }

    /** An optional string member: absent is null; null or another type is refused, never coerced. */
    private static String optional(Map<String, Object> m, String k) {
        if (!m.containsKey(k)) {
            return null;
        }
        if (m.get(k) instanceof String v) {
            return v;
        }
        throw new IllegalArgumentException(k + " must be a string");
    }

    private static String str(Map<String, Object> m, String k) {
        Object v = Objects.requireNonNull(m.get(k), "missing " + k);
        if (v instanceof String s) {
            return s;
        }
        throw new IllegalArgumentException(k + " must be a string");
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> map(Object o) {
        return (Map<String, Object>) Objects.requireNonNull(o, "missing object");
    }

    @SuppressWarnings("unchecked")
    private static List<Object> list(Map<String, Object> m, String k) {
        return (List<Object>) Objects.requireNonNull(m.get(k), "missing " + k);
    }
}
