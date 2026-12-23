package org.dynamisengine.literarynlp.assessment;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.dynamisengine.literarynlp.contract.DigestDomain;
import org.dynamisengine.literarynlp.contract.Outcome;
import org.dynamisengine.literarynlp.contract.Status;
import org.dynamisengine.literarynlp.contract.TypedDigest;
import org.dynamisengine.literarynlp.journal.AppendRequest;
import org.dynamisengine.literarynlp.journal.Cancellation;
import org.dynamisengine.literarynlp.journal.Commit;
import org.dynamisengine.literarynlp.journal.Entry;
import org.dynamisengine.literarynlp.journal.JournalStore;
import org.dynamisengine.literarynlp.scope.Projection;
import org.dynamisengine.literarynlp.scope.Scope;
import org.dynamisengine.literarynlp.span.QuoteBinder;
import org.dynamisengine.literarynlp.span.QuoteBinding;
import org.dynamisengine.literarynlp.span.TextItem;

/**
 * The assessment lifecycle (04): a reading is sealed against an exact projection, stored, then
 * presented by a consumer; only a presented, complete, current literary assessment opens the interview.
 * Sealing never acknowledges: acknowledgment means the consumer delivered the assessment.
 */
public final class Assessments {
    /** Journal kind of a sealed assessment. */
    public static final String SEALED = "assessment.sealed";
    /** Journal kind of a presentation (delivery) receipt. */
    public static final String PRESENTED = "assessment.presented";

    /** Gate refusal codes (the reason starts with the code). */
    public enum Gate { NO_READER, SEAL_INVALID, PREFIX_REPORT, PARTIAL_COVERAGE, WRONG_REVISION, NOT_PRESENTED }

    private Assessments() {
    }

    /**
     * Seals a recorded reading against a projection. Every quotation must bind exactly once inside the
     * visible scope, so a reading cannot cite text the reader could not see.
     */
    public static Outcome<SealedAssessment> seal(Projection projection, RecordedReading reading,
                                                 org.dynamisengine.literarynlp.scope.SourceManifest manifest) {
        return seal(projection, reading, manifest, null);
    }

    /**
     * Seals a recorded reading whose manifest digest predates the F1 encoding (LIT-002A). The receipt must
     * name the recorded digest and still verify against the manifest ({@code ManifestMigration}); the
     * recording itself is not changed. With a null receipt this is {@link #seal(Projection, RecordedReading,
     * org.dynamisengine.literarynlp.scope.SourceManifest)}.
     */
    public static Outcome<SealedAssessment> seal(Projection projection, RecordedReading reading,
                                                 org.dynamisengine.literarynlp.scope.SourceManifest manifest,
                                                 org.dynamisengine.literarynlp.scope.ManifestMigration.Receipt receipt) {
        Object recorded = reading.source().get("manifest");
        if (recorded != null && !manifest.digest().wire().equals(recorded)) {
            boolean migrated = receipt != null && receipt.from().equals(recorded)
                    && org.dynamisengine.literarynlp.scope.ManifestMigration.verifies(receipt, manifest);
            if (!migrated) {
                if (manifest.hasExtensions() && manifest.legacyDigest().wire().equals(recorded)) {
                    return Outcome.refused(Status.STALE, "the recording names this manifest in the 0.2.0 release-"
                            + "candidate encoding, which left out its extension members; verify a manifest migration "
                            + "receipt and seal with it");
                }
                return Outcome.refused(Status.STALE, "the recording was made for another source manifest");
            }
        }
        Scope scope = projection.scope();
        boolean prefix = scope.view() == Scope.View.FIRST_READING && scope.through() != null;
        String kind = prefix ? SealedAssessment.PREFIX : SealedAssessment.LITERARY;
        List<TextItem> visible = new ArrayList<>();
        for (Projection.Item i : projection.items()) {
            visible.add(i.text());
        }
        for (RecordedReading.Entry e : reading.entries()) {
            for (String q : e.quotes()) {
                Outcome<QuoteBinding> b = QuoteBinder.bind(visible, q, QuoteBinder.Options.NONE);
                if (!(b instanceof Outcome.Complete<QuoteBinding> c) || c.result().status() != QuoteBinding.Kind.EXACT) {
                    return Outcome.refused(Status.INVALID_INPUT, "entry " + e.id()
                            + " quotes text that does not bind exactly once in the visible scope");
                }
            }
        }
        Map<String, Object> coverage = new LinkedHashMap<>();
        coverage.put("projectionComplete", projection.coverage().complete());
        coverage.put("readerComplete", reading.complete());
        coverage.put("items", (long) projection.items().size());
        boolean replay = "RECORDED".equals(reading.reader().kind());
        String source = projection.digest().wire();
        Map<String, Object> visibleScope = scope.publicForm(projection.boundary());
        TypedDigest content = SealedAssessment.contentOf(reading.entries());
        TypedDigest seal = TypedDigest.ofCanonical(DigestDomain.ASSESSMENT_SEAL, SealedAssessment.sealed(kind, source,
                visibleScope, reading.reader(), reading.settings(), coverage, content, replay));
        return Outcome.complete(new SealedAssessment("as" + seal.prefix(20), kind, source, visibleScope, reading.reader(),
                reading.settings(), coverage, reading.entries(), replay, content, seal));
    }

    /** Stores a sealed assessment durably (this is not an acknowledgment). */
    public static Outcome<Commit> store(JournalStore store, SealedAssessment a) throws IOException {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("assessment", a.toCanonical());
        return store.append(new AppendRequest("seal:" + a.id(), store.head(), SEALED, body), Cancellation.NONE);
    }

    /** Records that a consumer delivered the exact assessment to the author. */
    public static Outcome<Commit> present(JournalStore store, SealedAssessment a, String consumer) throws IOException {
        Entry sealed = store.entries().stream().filter(e -> SEALED.equals(e.kind())
                && a.id().equals(((Map<?, ?>) e.body().get("assessment")).get("id"))).findFirst().orElse(null);
        if (sealed == null) {
            return Outcome.refused(Status.NO_MATCH, "the assessment was never stored");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("assessment", a.id());
        body.put("seal", a.seal().wire());
        body.put("consumer", consumer);
        body.put("refs", List.of(sealed.entryId()));
        return store.append(new AppendRequest("present:" + a.id(), store.head(), PRESENTED, body), Cancellation.NONE);
    }

    /**
     * The interview gate: the latest stored assessment must be a verified, complete literary
     * assessment of the current projection, and presented.
     */
    @SuppressWarnings("unchecked")
    public static Outcome<SealedAssessment> gate(List<Entry> journal, Projection current) {
        SealedAssessment latest = null;
        for (Entry e : journal) {
            if (SEALED.equals(e.kind()) && !e.marker()) {
                latest = SealedAssessment.fromCanonical((Map<String, Object>) e.body().get("assessment"));
            }
        }
        if (latest == null) {
            return refuse(Status.PROVIDER_UNAVAILABLE, Gate.NO_READER, "no literary reader has read this work");
        }
        if (!latest.verify()) {
            return refuse(Status.INVALID_INPUT, Gate.SEAL_INVALID, "the stored assessment does not match its seal");
        }
        if (SealedAssessment.PREFIX.equals(latest.kind())) {
            return refuse(Status.UNSUPPORTED, Gate.PREFIX_REPORT, "a prefix report is not interview-eligible");
        }
        if (!latest.complete()) {
            return refuse(Status.UNSUPPORTED, Gate.PARTIAL_COVERAGE, "the reading does not cover every visible item");
        }
        if (!latest.sourceRevision().equals(current.digest().wire())) {
            return refuse(Status.STALE, Gate.WRONG_REVISION, "the assessment was made for another revision");
        }
        String id = latest.id();
        String seal = latest.seal().wire();
        boolean presented = journal.stream().anyMatch(e -> PRESENTED.equals(e.kind()) && !e.marker()
                && id.equals(e.body().get("assessment")) && seal.equals(e.body().get("seal")));
        if (!presented) {
            return refuse(Status.CONFLICT, Gate.NOT_PRESENTED, "the assessment is sealed but has not been presented");
        }
        return Outcome.complete(latest);
    }

    private static Outcome<SealedAssessment> refuse(Status s, Gate g, String why) {
        return Outcome.refused(s, g.name() + ": " + why);
    }
}
