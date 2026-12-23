package org.dynamisengine.literarynlp.journal;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;
import org.dynamisengine.literarynlp.contract.CanonicalJson;
import org.dynamisengine.literarynlp.contract.DigestDomain;
import org.dynamisengine.literarynlp.contract.TypedDigest;

/**
 * A request to append one entry. The retry key is chosen by the client before the first attempt and
 * reused for every retry; the request identity is the {@code journal-request.v1} digest of kind and
 * canonical body (not of the expected head, so a retry after refreshing the head is still the same
 * request).
 *
 * @param retryKey client retry key, 8-128 characters of {@code [A-Za-z0-9._:-]}
 * @param expected the head the client previewed against
 * @param kind     entry kind
 * @param body     canonical body
 */
public record AppendRequest(String retryKey, Head expected, String kind, Map<String, Object> body) {
    private static final Pattern KEY = Pattern.compile("[A-Za-z0-9._:-]{8,128}");
    private static final Pattern KIND = Pattern.compile("[a-z][a-z0-9.-]{0,63}");

    /** Validates. */
    public AppendRequest {
        if (retryKey == null || !KEY.matcher(retryKey).matches()) {
            throw new IllegalArgumentException("retry key must be 8-128 characters of [A-Za-z0-9._:-]");
        }
        Objects.requireNonNull(expected, "expected");
        if (kind == null || !KIND.matcher(kind).matches()) {
            throw new IllegalArgumentException("invalid entry kind");
        }
        body = java.util.Collections.unmodifiableMap(new java.util.TreeMap<>(Map.copyOf(body))); // members in key order (F2)
    }

    /** Canonical payload written into the frame. */
    byte[] payload() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("kind", kind);
        m.put("body", body);
        return CanonicalJson.write(m);
    }

    /** Request identity. */
    TypedDigest identity() {
        return TypedDigest.of(DigestDomain.JOURNAL_REQUEST, payload());
    }
}
