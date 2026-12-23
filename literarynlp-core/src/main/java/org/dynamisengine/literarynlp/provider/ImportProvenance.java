package org.dynamisengine.literarynlp.provider;

import java.util.Objects;
import org.dynamisengine.literarynlp.contract.TypedDigest;

/**
 * Generation provenance an import must carry: the generator, the projection it was generated from,
 * and the digest of the exact bytes the generator received. A matching digest is necessary evidence
 * of origin, never sufficient proof: the generator must also be trusted by the plan.
 *
 * @param generator  {@code tool@version}
 * @param projection digest of the projection the input was exported from
 * @param input      {@link org.dynamisengine.literarynlp.contract.DigestDomain#IMPORT_INPUT} digest of the exact input bytes
 */
public record ImportProvenance(String generator, TypedDigest projection, TypedDigest input) {
    /** Presence. */
    public ImportProvenance {
        Objects.requireNonNull(generator, "generator");
        Objects.requireNonNull(projection, "projection");
        Objects.requireNonNull(input, "input");
    }
}
