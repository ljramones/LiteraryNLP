package org.dynamisengine.literarynlp.scope;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.regex.Pattern;
import org.dynamisengine.literarynlp.contract.TypedDigest;

/**
 * SRC-01 manifest entry for one logical item: a stable key, its content revision, explicit ordinals
 * in independently ordered sequences, a content role and three separately recorded states. A move
 * changes an ordinal, never the key or revision. Title, synopsis and parent path are private author
 * metadata: a projection never exposes them.
 *
 * @param key            stable logical item key (author or adapter supplied)
 * @param provisionalKey true when an adapter invented the key; such keys are labelled provisional
 * @param parentPath     binder-like container keys, outermost first (private)
 * @param ordinals       explicit ordinal per sequence name, e.g. {@code reading}, {@code publication}, {@code draft}
 * @param role           content role ({@link ContentRole})
 * @param language       BCP 47 language hint, e.g. {@code en}
 * @param composition    writing state
 * @param authorization  reader authorization
 * @param processing     processing state
 * @param gapVisible     the author explicitly permits a content-free gap marker for this item
 * @param content        typed digest of the raw content bytes, or null when there is no prose
 * @param title          private title, possibly empty
 * @param synopsis       private synopsis, possibly empty
 */
public record ManifestItem(String key, boolean provisionalKey, List<String> parentPath, Map<String, Long> ordinals,
                           String role, String language, Composition composition, Authorization authorization,
                           Processing processing, boolean gapVisible, TypedDigest content, String title,
                           String synopsis) {

    private static final Pattern KEY = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._:/-]{0,199}");
    private static final Pattern SEQUENCE = Pattern.compile("[a-z][a-z0-9-]{0,31}");
    private static final Pattern LANGUAGE = Pattern.compile("[a-z]{2,3}(-[A-Za-z0-9]{1,8})*");

    /** Validates and copies. */
    public ManifestItem {
        if (key == null || !KEY.matcher(key).matches()) {
            throw new IllegalArgumentException("item key must be 1-200 characters of [A-Za-z0-9._:/-]");
        }
        parentPath = List.copyOf(parentPath);
        TreeMap<String, Long> o = new TreeMap<>();
        for (Map.Entry<String, Long> e : ordinals.entrySet()) {
            if (!SEQUENCE.matcher(e.getKey()).matches() || e.getValue() == null || e.getValue() < 0) {
                throw new IllegalArgumentException("invalid ordinal in item " + key);
            }
            o.put(e.getKey(), e.getValue());
        }
        ordinals = java.util.Collections.unmodifiableMap(o);
        if (!ContentRole.isValid(role)) {
            throw new IllegalArgumentException("invalid content role in item " + key);
        }
        if (language == null || !LANGUAGE.matcher(language).matches()) {
            throw new IllegalArgumentException("invalid language hint in item " + key);
        }
        Objects.requireNonNull(composition, "composition");
        Objects.requireNonNull(authorization, "authorization");
        Objects.requireNonNull(processing, "processing");
        if (composition.hasProse() != (content != null)) {
            throw new IllegalArgumentException("item " + key + ": written or partial items need content; others have none");
        }
        title = title == null ? "" : title;
        synopsis = synopsis == null ? "" : synopsis;
    }

    /** A written, included, read prose item with no private metadata. */
    public static ManifestItem prose(String key, long readingOrdinal, TypedDigest content) {
        return new ManifestItem(key, false, List.of(), Map.of("reading", readingOrdinal), ContentRole.PROSE, "en",
                Composition.WRITTEN, Authorization.INCLUDED, Processing.READ, false, content, "", "");
    }

    /** Copy with another content revision (an edit). */
    public ManifestItem withContent(TypedDigest newContent) {
        return new ManifestItem(key, provisionalKey, parentPath, ordinals, role, language, composition, authorization,
                processing, gapVisible, newContent, title, synopsis);
    }

    /** Copy with another ordinal in one sequence (a move). */
    public ManifestItem withOrdinal(String sequence, long ordinal) {
        Map<String, Long> o = new LinkedHashMap<>(ordinals);
        o.put(sequence, ordinal);
        return new ManifestItem(key, provisionalKey, parentPath, o, role, language, composition, authorization,
                processing, gapVisible, content, title, synopsis);
    }

    /** Copy with other private metadata. */
    public ManifestItem withPrivate(String newTitle, String newSynopsis, List<String> newParentPath) {
        return new ManifestItem(key, provisionalKey, newParentPath, ordinals, role, language, composition, authorization,
                processing, gapVisible, content, newTitle, newSynopsis);
    }

    /** Copy with other states. */
    public ManifestItem withStates(Composition c, Authorization a, Processing p, boolean gap) {
        return new ManifestItem(key, provisionalKey, parentPath, ordinals, role, language, c, a, p, gap,
                c.hasProse() ? content : null, title, synopsis);
    }

    /** Canonical form (private fields included: manifests are author-side data). */
    public Map<String, Object> toCanonical() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("key", key);
        if (provisionalKey) {
            m.put("provisionalKey", true);
        }
        m.put("parentPath", new ArrayList<Object>(parentPath));
        m.put("ordinals", new LinkedHashMap<String, Object>(ordinals));
        m.put("role", role);
        m.put("language", language);
        m.put("composition", composition.name());
        m.put("authorization", authorization.name());
        m.put("processing", processing.name());
        if (gapVisible) {
            m.put("gapVisible", true);
        }
        if (content != null) {
            m.put("content", content.wire());
        }
        if (!title.isEmpty()) {
            m.put("title", title);
        }
        if (!synopsis.isEmpty()) {
            m.put("synopsis", synopsis);
        }
        return m;
    }
}
