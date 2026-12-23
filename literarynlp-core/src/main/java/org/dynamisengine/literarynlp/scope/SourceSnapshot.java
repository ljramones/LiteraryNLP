package org.dynamisengine.literarynlp.scope;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import org.dynamisengine.literarynlp.contract.CanonicalJson;
import org.dynamisengine.literarynlp.contract.DigestDomain;
import org.dynamisengine.literarynlp.contract.Outcome;
import org.dynamisengine.literarynlp.contract.Status;
import org.dynamisengine.literarynlp.contract.TypedDigest;

/**
 * An immutable snapshot: a manifest plus the exact bytes of every content revision it names, keyed by
 * typed digest. Content whose bytes do not match its digest is never admitted.
 */
public final class SourceSnapshot {
    private final SourceManifest manifest;
    private final Map<TypedDigest, byte[]> content;

    private SourceSnapshot(SourceManifest manifest, Map<TypedDigest, byte[]> content) {
        this.manifest = manifest;
        this.content = content;
    }

    /** Builds a snapshot, verifying every supplied content digest. Missing content is allowed here and reported by projection. */
    public static Outcome<SourceSnapshot> of(SourceManifest manifest, Map<TypedDigest, byte[]> content) {
        Objects.requireNonNull(manifest, "manifest");
        Map<TypedDigest, byte[]> copy = new HashMap<>();
        for (Map.Entry<TypedDigest, byte[]> e : content.entrySet()) {
            TypedDigest actual = TypedDigest.of(DigestDomain.ITEM_CONTENT, e.getValue());
            if (!actual.equals(e.getKey())) {
                return Outcome.refused(Status.INVALID_INPUT, "content does not match its digest");
            }
            copy.put(e.getKey(), e.getValue().clone());
        }
        return Outcome.complete(new SourceSnapshot(manifest, Collections.unmodifiableMap(copy)));
    }

    /** Builds a snapshot from item texts keyed by item key (a convenience for tests and fixtures). */
    public static SourceSnapshot ofTexts(SourceManifest manifest, Map<String, byte[]> byKey) {
        Map<TypedDigest, byte[]> content = new HashMap<>();
        for (byte[] b : byKey.values()) {
            content.put(TypedDigest.of(DigestDomain.ITEM_CONTENT, b), b);
        }
        return of(manifest, content).value();
    }

    /**
     * Loads a source directory: {@code manifest.json} plus content files named in each item's
     * {@code "file"} member, relative to the directory. Paths are confined to the directory and
     * symbolic links are refused. Files are read as bytes; decoding happens once, at projection.
     */
    public static Outcome<SourceSnapshot> load(Path dir) throws IOException {
        Path root = dir.toAbsolutePath().normalize();
        Map<String, Object> m;
        try {
            Object v = CanonicalJson.parse(Files.readAllBytes(root.resolve("manifest.json")));
            if (!(v instanceof Map<?, ?>)) {
                return Outcome.refused(Status.INVALID_INPUT, "manifest.json is not an object");
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> mm = (Map<String, Object>) v;
            m = mm;
        } catch (CanonicalJson.CanonicalJsonException e) {
            return Outcome.refused(Status.INVALID_INPUT, "manifest.json: " + e.getMessage());
        }
        Outcome<SourceManifest> parsed = SourceManifest.fromCanonical(m);
        if (!(parsed instanceof Outcome.Complete<SourceManifest> ok)) {
            return ((Outcome.Refused<SourceManifest>) parsed).as();
        }
        Map<TypedDigest, byte[]> content = new HashMap<>();
        @SuppressWarnings("unchecked")
        java.util.List<Object> items = (java.util.List<Object>) m.get("items");
        for (Object o : items) {
            @SuppressWarnings("unchecked")
            Map<String, Object> im = (Map<String, Object>) o;
            Object file = im.get("file");
            if (file == null) {
                continue;
            }
            Path p = root.resolve((String) file).normalize();
            if (!p.startsWith(root) || ((String) file).startsWith("/")) {
                return Outcome.refused(Status.INVALID_INPUT, "content path escapes the source directory");
            }
            if (Files.isSymbolicLink(p) || !Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS)) {
                continue;
            }
            byte[] b = Files.readAllBytes(p);
            content.put(TypedDigest.of(DigestDomain.ITEM_CONTENT, b), b);
        }
        return of(ok.result(), content);
    }

    /** The manifest. */
    public SourceManifest manifest() {
        return manifest;
    }

    /** A copy of the bytes for a content digest, or null when absent. */
    public byte[] content(TypedDigest digest) {
        byte[] b = content.get(digest);
        return b == null ? null : b.clone();
    }

    /** A new snapshot with an item's content replaced (an edit), keeping every other item. */
    public SourceSnapshot withItemText(String key, byte[] newBytes) {
        ManifestItem item = manifest.item(key);
        if (item == null) {
            throw new IllegalArgumentException("no item " + key);
        }
        TypedDigest d = TypedDigest.of(DigestDomain.ITEM_CONTENT, newBytes);
        Map<TypedDigest, byte[]> c = new HashMap<>(content);
        c.put(d, newBytes.clone());
        return new SourceSnapshot(manifest.with(item.withContent(d)), Collections.unmodifiableMap(c));
    }

    /** A new snapshot with another manifest, keeping the content store (and adding content). */
    public SourceSnapshot withManifest(SourceManifest newManifest, Map<String, byte[]> addedContent) {
        Map<TypedDigest, byte[]> c = new HashMap<>(content);
        for (byte[] b : addedContent.values()) {
            c.put(TypedDigest.of(DigestDomain.ITEM_CONTENT, b), b.clone());
        }
        return new SourceSnapshot(newManifest, Collections.unmodifiableMap(c));
    }
}
