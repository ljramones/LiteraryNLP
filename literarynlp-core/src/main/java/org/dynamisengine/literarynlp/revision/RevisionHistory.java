package org.dynamisengine.literarynlp.revision;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.dynamisengine.literarynlp.contract.TypedDigest;
import org.dynamisengine.literarynlp.span.TextItem;

/**
 * Content-addressed item revisions (REV-01 snapshot ancestry), so anchors made against an old revision
 * can be aligned to the current one. Missing history degrades alignment to quote-and-context search.
 */
public final class RevisionHistory {
    private final Map<TypedDigest, TextItem> byRevision = new ConcurrentHashMap<>();

    /** Records an item revision. */
    public RevisionHistory add(TextItem item) {
        byRevision.putIfAbsent(item.revision(), item);
        return this;
    }

    /** Records every item of a map. */
    public RevisionHistory addAll(Map<String, TextItem> items) {
        items.values().forEach(this::add);
        return this;
    }

    /** An item revision, if known. */
    public Optional<TextItem> get(TypedDigest revision) {
        return Optional.ofNullable(byRevision.get(revision));
    }

    /** Forgets a revision (purge of derived copies). */
    public void remove(TypedDigest revision) {
        byRevision.remove(revision);
    }
}
