package org.dynamisengine.literarynlp.ontology;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Record metadata shared by every ontology record (03 §1): schema, producer and version, origin,
 * world and branch, disclosure position and visibility.
 *
 * @param schema          record schema
 * @param producer        producer ID
 * @param producerVersion producer version
 * @param origin          where the record came from (scripted fixtures are scored separately)
 * @param world           world (universe)
 * @param branch          branch
 * @param disclosure      reading position at which the record's support becomes visible to a reader
 * @param visibility      text-derived or author-private
 */
public record Meta(String schema, String producer, String producerVersion, Origin origin, String world, String branch,
                   long disclosure, Visibility visibility) {
    /** Ontology schema. */
    public static final String SCHEMA = "literarynlp.ontology.v1";

    /** Record origin. */
    public enum Origin {
        /** Extracted from source prose by a provider. */
        SOURCE_EXTRACTION,
        /** Scripted semantic fixture; never counts as successful extraction. */
        SCRIPTED_FIXTURE,
        /** An author decision. */
        AUTHOR_DECISION,
        /** A trusted import. */
        IMPORT
    }

    /** Who may see a record. */
    public enum Visibility {
        /** Supported by the text: visible from its disclosure position on. */
        TEXT,
        /** Author-private (decisions, notes, private bridges). Never shown to a reader view. */
        AUTHOR_PRIVATE
    }

    /** Presence. */
    public Meta {
        Objects.requireNonNull(schema, "schema");
        Objects.requireNonNull(producer, "producer");
        Objects.requireNonNull(producerVersion, "producerVersion");
        Objects.requireNonNull(origin, "origin");
        Objects.requireNonNull(world, "world");
        Objects.requireNonNull(branch, "branch");
        Objects.requireNonNull(visibility, "visibility");
    }

    /** Scripted fixture metadata in a world and branch, disclosed at a position. */
    public static Meta scripted(String world, String branch, long disclosure) {
        return new Meta(SCHEMA, "literarynlp.fixture", "0.2.0", Origin.SCRIPTED_FIXTURE, world, branch, disclosure,
                Visibility.TEXT);
    }

    /** The same metadata made author-private. */
    public Meta authorPrivate() {
        return new Meta(schema, producer, producerVersion, origin, world, branch, disclosure, Visibility.AUTHOR_PRIVATE);
    }

    /** The same metadata with another origin. */
    public Meta withOrigin(Origin o) {
        return new Meta(schema, producer, producerVersion, o, world, branch, disclosure, visibility);
    }

    /** The same metadata disclosed at another position. */
    public Meta at(long position) {
        return new Meta(schema, producer, producerVersion, origin, world, branch, position, visibility);
    }

    /** Canonical form. */
    public Map<String, Object> toCanonical() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("schema", schema);
        m.put("producer", producer + "@" + producerVersion);
        m.put("origin", origin.name());
        m.put("world", world);
        m.put("branch", branch);
        m.put("disclosure", disclosure);
        m.put("visibility", visibility.name());
        return m;
    }
}
