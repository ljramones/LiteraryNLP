package org.dynamisengine.literarynlp.contract;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * K2 typed, domain-separated SHA-256 digest. The hashed input is
 * {@code "literarynlp-digest" 0x00 <domain wire name> 0x00 <8-byte big-endian length> <bytes>}, and the
 * wire form is {@code sha256:<domain>:<64 lowercase hex>}. 0.1.0 digests ({@code sha256:<hex>}) are a
 * different, untyped form and are never compared with these.
 *
 * @param domain what the digest identifies
 * @param hex    64 lowercase hexadecimal digits
 */
public record TypedDigest(DigestDomain domain, String hex) implements Comparable<TypedDigest> {

    private static final Pattern HEX64 = Pattern.compile("[0-9a-f]{64}");
    private static final byte[] PREFIX = "literarynlp-digest".getBytes(StandardCharsets.US_ASCII);

    /** Validates the parts. */
    public TypedDigest {
        Objects.requireNonNull(domain, "domain");
        if (hex == null || !HEX64.matcher(hex).matches()) {
            throw new IllegalArgumentException("digest must be 64 lowercase hex digits");
        }
    }

    /** Digest of canonical bytes in a domain. */
    public static TypedDigest of(DigestDomain domain, byte[] bytes) {
        MessageDigest md = sha256();
        md.update(PREFIX);
        md.update((byte) 0);
        md.update(domain.wire().getBytes(StandardCharsets.US_ASCII));
        md.update((byte) 0);
        md.update(ByteBuffer.allocate(8).putLong(bytes.length).array());
        md.update(bytes);
        return new TypedDigest(domain, HexFormat.of().formatHex(md.digest()));
    }

    /** Digest of a value's canonical JSON bytes in a domain. */
    public static TypedDigest ofCanonical(DigestDomain domain, Object canonicalValue) {
        return of(domain, CanonicalJson.write(canonicalValue));
    }

    /** Parses the wire form. */
    public static TypedDigest parse(String wire) {
        if (wire == null || !wire.startsWith("sha256:")) {
            throw new IllegalArgumentException("not a typed digest");
        }
        int sep = wire.lastIndexOf(':');
        if (sep <= "sha256:".length()) {
            throw new IllegalArgumentException("typed digest lacks a domain");
        }
        return new TypedDigest(DigestDomain.fromWire(wire.substring("sha256:".length(), sep)), wire.substring(sep + 1));
    }

    /** Wire form {@code sha256:<domain>:<hex>}. */
    public String wire() {
        return "sha256:" + domain.wire() + ":" + hex;
    }

    /** The first {@code n} hex digits, for compact identifiers (n between 8 and 64). */
    public String prefix(int n) {
        if (n < 8 || n > 64) {
            throw new IllegalArgumentException("prefix length " + n);
        }
        return hex.substring(0, n);
    }

    /** Raw 32 bytes. */
    public byte[] bytes() {
        return HexFormat.of().parseHex(hex);
    }

    @Override
    public int compareTo(TypedDigest o) {
        int c = domain.wire().compareTo(o.domain.wire());
        return c != 0 ? c : hex.compareTo(o.hex);
    }

    @Override
    public String toString() {
        return wire();
    }

    static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
