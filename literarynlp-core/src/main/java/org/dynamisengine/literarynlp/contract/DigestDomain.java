package org.dynamisengine.literarynlp.contract;

/**
 * K2 digest domains. Every digest is computed over canonical bytes prefixed by the domain's wire name,
 * so equal bytes hashed for different purposes never collide and a digest names what it identifies.
 * Wire names are stable; a changed input definition gets a new versioned name.
 */
public enum DigestDomain {
    /** The exact bytes of one source item revision. */
    ITEM_CONTENT("item-content.v1"),
    /** A canonical source manifest. */
    MANIFEST("manifest.v1"),
    /** A canonical scope description. */
    SCOPE("scope.v1"),
    /** The visible inputs of one projection (visible item identities and gaps only). */
    PROJECTION("projection.v1"),
    /** Inputs of a scope-local identifier (occurrence, referent, event, item). */
    LOCAL_ID("local-id.v1"),
    /** A canonical run manifest. */
    RUN_MANIFEST("run-manifest.v1"),
    /** A provider plan. */
    PROVIDER_PLAN("provider-plan.v1"),
    /** The exact bytes an import claims to have been generated from. */
    IMPORT_INPUT("import-input.v1"),
    /** The content of a literary assessment. */
    ASSESSMENT_CONTENT("assessment-content.v1"),
    /** The seal binding an assessment's identity and content. */
    ASSESSMENT_SEAL("assessment-seal.v1"),
    /** A presentation receipt. */
    PRESENTATION("presentation.v1"),
    /** One framed journal record (header fields and payload). */
    JOURNAL_RECORD("journal-record.v1"),
    /** The canonical request a journal record answers (retry identity). */
    JOURNAL_REQUEST("journal-request.v1"),
    /** A client retry key, so the store never holds the raw key. */
    RETRY_KEY("retry-key.v1"),
    /** A topic: aspect plus anchored subjects within a scope. */
    TOPIC("topic.v1"),
    /** A notice key: issue, change and transition. */
    NOTICE("notice.v1"),
    /** A journal generation's retained content. */
    GENERATION("generation.v1"),
    /** An exported artifact. */
    EXPORT("export.v1"),
    /** A migration source (a released log), recorded in a migration receipt. */
    MIGRATION_SOURCE("migration-source.v1"),
    /** A sealed assessment's reader entry set. */
    READER_ENTRY("reader-entry.v1"),
    /** An identity-correction preview. */
    PREVIEW("preview.v1"),
    /** A benchmark's canonical recomputation result (equality checks only). */
    RUN_RESULT("run-result.v1"),
    /** A canonical source manifest that carries extension members (F1, LIT-002A); see {@link #MANIFEST}. */
    MANIFEST_V2("manifest.v2"),
    /** A manifest migration receipt (F1, LIT-002A). */
    MANIFEST_MIGRATION("manifest-migration.v1");

    private final String wire;

    DigestDomain(String wire) {
        this.wire = wire;
    }

    /** Stable wire name. */
    public String wire() {
        return wire;
    }

    /** The domain with this wire name. */
    public static DigestDomain fromWire(String wire) {
        for (DigestDomain d : values()) {
            if (d.wire.equals(wire)) {
                return d;
            }
        }
        throw new IllegalArgumentException("unknown digest domain " + wire);
    }
}
