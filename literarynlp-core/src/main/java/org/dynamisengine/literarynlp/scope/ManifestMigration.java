package org.dynamisengine.literarynlp.scope;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import org.dynamisengine.literarynlp.contract.DigestDomain;
import org.dynamisengine.literarynlp.contract.Outcome;
import org.dynamisengine.literarynlp.contract.Status;
import org.dynamisengine.literarynlp.contract.TypedDigest;

/**
 * Verified migration of a recorded manifest digest across the F1 encoding change (LIT-002A).
 *
 * <p>The 0.2.0 release candidate read a manifest's extension members and then dropped them, so the
 * {@code manifest.v1} digest it recorded for a manifest that has extensions does not cover them. Since
 * 0.2.0 such a manifest is digested as {@code manifest.v2}, with the extensions included. A recording
 * made against the old digest is never quietly re-read as the new one. A receipt shows that the
 * recorded value is exactly the old encoding of this manifest as it is now, and names the new digest.
 * Nothing is rewritten: the recording, the manifest and any store stay as they are, and the receipt is
 * a separate document.
 *
 * <p>What the old digest never covered cannot be recovered from it. A receipt therefore binds the
 * recording to the extension values present now and says so ({@code omittedValues}). It cannot prove
 * those values are the ones the recording saw. A recorded digest that matches neither encoding of the
 * manifest is refused: the manifest changed, and no receipt can say how.
 */
public final class ManifestMigration {
    /** Receipt schema. */
    public static final String SCHEMA = "literarynlp.manifest-migration-receipt.v1";
    /** The encoding a receipt migrates from. */
    public static final String FROM_ENCODING = "manifest.v1 (0.2.0 release candidate: extension members omitted)";
    /** The encoding a receipt migrates to. */
    public static final String TO_ENCODING = "manifest.v2 (extension members included)";

    private ManifestMigration() {
    }

    /**
     * A verified receipt.
     *
     * @param from           the recorded digest (the release-candidate encoding of the manifest)
     * @param to             the manifest's digest now
     * @param omittedMembers number of extension values the old encoding left out (values never quoted)
     */
    public record Receipt(String from, String to, long omittedMembers) {
        /** Validates. */
        public Receipt {
            Objects.requireNonNull(from, "from");
            Objects.requireNonNull(to, "to");
        }

        /** Canonical form. */
        public Map<String, Object> toCanonical() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("schema", SCHEMA);
            m.put("from", from);
            m.put("fromEncoding", FROM_ENCODING);
            m.put("to", to);
            m.put("toEncoding", TO_ENCODING);
            m.put("omittedMembers", omittedMembers);
            m.put("omittedValues", "unrecoverable: the recorded digest never covered them; this receipt binds the "
                    + "recording to the values present now");
            m.put("verified", true);
            return m;
        }

        /** K2 digest of the receipt. */
        public TypedDigest digest() {
            return TypedDigest.ofCanonical(DigestDomain.MANIFEST_MIGRATION, toCanonical());
        }
    }

    /**
     * Verifies that {@code recorded} is the release-candidate digest of {@code manifest} and returns a
     * receipt. Refused with {@code INVALID_INPUT} when the recording already names the manifest (nothing
     * to migrate), and with {@code STALE} when it names neither encoding.
     */
    public static Outcome<Receipt> verify(SourceManifest manifest, String recorded) {
        Objects.requireNonNull(manifest, "manifest");
        String now = manifest.digest().wire();
        if (now.equals(recorded)) {
            return Outcome.refused(Status.INVALID_INPUT, "nothing to migrate: the recording already names this manifest");
        }
        if (manifest.hasExtensions() && manifest.legacyDigest().wire().equals(recorded)) {
            return Outcome.complete(new Receipt(recorded, now, manifest.extensionCount()));
        }
        return Outcome.refused(Status.STALE, "the recorded digest is neither encoding of this manifest: the manifest "
                + "changed since the recording, and what an earlier encoding left out cannot be recovered from a digest");
    }

    /** True when the receipt still verifies against the manifest as it is now. */
    public static boolean verifies(Receipt receipt, SourceManifest manifest) {
        return receipt != null && verify(manifest, receipt.from()) instanceof Outcome.Complete<Receipt> c
                && c.result().equals(receipt);
    }
}
