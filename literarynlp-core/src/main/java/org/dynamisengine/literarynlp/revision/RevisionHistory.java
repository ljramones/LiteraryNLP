package org.dynamisengine.literarynlp.revision;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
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
    private final List<Map<String, TextItem>> lineage = new ArrayList<>();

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

    /**
     * Records a successive revision of the whole work. Committed revisions form a lineage: an anchor is
     * carried forward one revision at a time while each step is confident, so a line that moves and is
     * later edited is still recognized as edited (with its lineage) rather than lost.
     */
    public synchronized RevisionHistory commit(Map<String, TextItem> items) {
        addAll(items);
        lineage.add(Map.copyOf(new LinkedHashMap<>(items)));
        return this;
    }

    /** The committed revisions, oldest first. */
    public synchronized List<Map<String, TextItem>> lineage() {
        return List.copyOf(lineage);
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
