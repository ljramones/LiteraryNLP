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
 * @param items      items in any order
 */
public record SourceManifest(String collection, String universe, String work, String edition, String branch,
                             List<ManifestItem> items) {

    /** Schema name. */
    public static final String SCHEMA = "literarynlp.manifest.v1";
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]{0,63}");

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
        return new SourceManifest(collection, universe, work, edition, branch, out);
    }

    /** A copy without the item with this key. */
    public SourceManifest without(String key) {
        return new SourceManifest(collection, universe, work, edition, branch,
                items.stream().filter(i -> !i.key().equals(key)).toList());
    }

    /** Canonical form, items sorted by key. */
    public Map<String, Object> toCanonical() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("schema", SCHEMA);
        m.put("collection", collection);
        m.put("universe", universe);
        m.put("work", work);
        m.put("edition", edition);
        m.put("branch", branch);
        List<Object> list = new ArrayList<>();
        items.stream().sorted((a, b) -> a.key().compareTo(b.key())).forEach(i -> list.add(i.toCanonical()));
        m.put("items", list);
        return m;
    }

    /** K2 digest of the canonical manifest (author-side; never shown to a reader). */
    public TypedDigest digest() {
        return TypedDigest.ofCanonical(DigestDomain.MANIFEST, toCanonical());
    }

    /** Reads the canonical form (whitespace allowed), refusing unknown schemas and critical extensions. */
    public static Outcome<SourceManifest> fromCanonical(Map<String, Object> m) {
        Object schema = m.get("schema");
        if (!SCHEMA.equals(schema)) {
            return Outcome.refused(Status.UNSUPPORTED, "manifest schema " + schema + " is not " + SCHEMA);
        }
        Outcome.Refused<SourceManifest> crit = Critical.check(m, Set.of());
        if (crit != null) {
            return crit;
        }
        try {
            List<ManifestItem> items = new ArrayList<>();
            for (Object o : list(m, "items")) {
                items.add(item(map(o)));
            }
            return Outcome.complete(new SourceManifest(str(m, "collection"), str(m, "universe"), str(m, "work"),
                    str(m, "edition"), str(m, "branch"), items));
        } catch (IllegalArgumentException | ClassCastException | NullPointerException e) {
            return Outcome.refused(Status.INVALID_INPUT, "invalid manifest: " + e.getMessage());
        }
    }

    private static ManifestItem item(Map<String, Object> m) {
        Map<String, Long> ordinals = new LinkedHashMap<>();
        for (Map.Entry<String, Object> e : map(m.get("ordinals")).entrySet()) {
            ordinals.put(e.getKey(), (Long) e.getValue());
        }
        List<String> path = new ArrayList<>();
        for (Object o : m.containsKey("parentPath") ? list(m, "parentPath") : List.of()) {
            path.add((String) o);
        }
        String content = (String) m.get("content");
        return new ManifestItem(str(m, "key"), Boolean.TRUE.equals(m.get("provisionalKey")), path, ordinals,
                str(m, "role"), str(m, "language"), Composition.valueOf(str(m, "composition")),
                Authorization.valueOf(str(m, "authorization")), Processing.valueOf(str(m, "processing")),
                Boolean.TRUE.equals(m.get("gapVisible")), content == null ? null : TypedDigest.parse(content),
                (String) m.get("title"), (String) m.get("synopsis"));
    }

    private static String str(Map<String, Object> m, String k) {
        return (String) Objects.requireNonNull(m.get(k), "missing " + k);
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
