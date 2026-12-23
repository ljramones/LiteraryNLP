package org.dynamisengine.literarynlp.journal;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.util.Arrays;
import org.dynamisengine.literarynlp.contract.DigestDomain;
import org.dynamisengine.literarynlp.contract.TypedDigest;

/**
 * K9 record framing, version 1. Big-endian:
 *
 * <pre>
 * magic "LNJ2" (4) | framing version u16 = 1 | flags u16 | header length u16 = 120 | kind u16
 * | sequence u64 | previous record hash (32) | retry-key digest (32) | request digest (32)
 * | payload length u32 | payload (canonical JSON) | record hash (32)
 * </pre>
 *
 * The record hash is the {@code journal-record.v1} typed digest of header and payload. No flag bit is
 * defined in version 1: any set bit is an unknown critical extension. The payload length is checked
 * against the store limit before anything is allocated.
 */
final class Frame {
    static final byte[] MAGIC = {'L', 'N', 'J', '2'};
    static final int VERSION = 1;
    static final int HEADER = 120;
    static final int HASH = 32;
    static final int KIND_ENTRY = 1;
    static final int KIND_MARKER = 2;
    static final int KNOWN_FLAGS = 0;

    /** Decoded frame. */
    record Decoded(int kind, int flags, long sequence, byte[] prev, byte[] retry, byte[] request, byte[] payload,
                   byte[] hash, long offset, long length) {
    }

    /** Outcome of reading one frame. */
    enum Read {
        /** A complete, valid frame. */
        OK,
        /** The file ends inside this frame. */
        INCOMPLETE,
        /** Structurally wrong: bad magic, version, header length, oversized payload or hash mismatch. */
        CORRUPT,
        /** Valid, but with flags this version does not know. */
        UNKNOWN_CRITICAL
    }

    /** Result of reading at an offset. */
    record Result(Read read, Decoded frame, String reason) {
    }

    private Frame() {
    }

    static byte[] encode(int kind, int flags, long sequence, byte[] prev, byte[] retry, byte[] request, byte[] payload) {
        ByteBuffer b = ByteBuffer.allocate(HEADER + payload.length + HASH);
        b.put(MAGIC).putShort((short) VERSION).putShort((short) flags).putShort((short) HEADER).putShort((short) kind)
                .putLong(sequence).put(prev).put(retry).put(request).putInt(payload.length).put(payload);
        byte[] hash = hash(b.array(), HEADER + payload.length);
        b.put(hash);
        return b.array();
    }

    static byte[] hash(byte[] bytes, int length) {
        return TypedDigest.of(DigestDomain.JOURNAL_RECORD, Arrays.copyOf(bytes, length)).bytes();
    }

    static Result read(FileChannel ch, long offset, long fileSize, int maxPayload) throws IOException {
        if (fileSize - offset < HEADER) {
            return new Result(Read.INCOMPLETE, null, "file ends inside a record header");
        }
        ByteBuffer h = ByteBuffer.allocate(HEADER);
        readFully(ch, h, offset);
        h.flip();
        byte[] magic = new byte[4];
        h.get(magic);
        if (!Arrays.equals(magic, MAGIC)) {
            return new Result(Read.CORRUPT, null, "bad record magic");
        }
        int version = Short.toUnsignedInt(h.getShort());
        int flags = Short.toUnsignedInt(h.getShort());
        int headerLen = Short.toUnsignedInt(h.getShort());
        int kind = Short.toUnsignedInt(h.getShort());
        if (version != VERSION || headerLen != HEADER) {
            return new Result(Read.UNKNOWN_CRITICAL, null, "unknown framing version " + version);
        }
        long sequence = h.getLong();
        byte[] prev = new byte[HASH];
        byte[] retry = new byte[HASH];
        byte[] request = new byte[HASH];
        h.get(prev).get(retry).get(request);
        long payloadLen = Integer.toUnsignedLong(h.getInt());
        if (payloadLen > maxPayload) {
            return new Result(Read.CORRUPT, null, "payload length " + payloadLen + " exceeds the limit");
        }
        if (fileSize - offset - HEADER < payloadLen + HASH) {
            return new Result(Read.INCOMPLETE, null, "file ends inside a record payload");
        }
        ByteBuffer p = ByteBuffer.allocate((int) payloadLen + HASH);
        readFully(ch, p, offset + HEADER);
        byte[] all = new byte[HEADER + (int) payloadLen];
        System.arraycopy(h.array(), 0, all, 0, HEADER);
        System.arraycopy(p.array(), 0, all, HEADER, (int) payloadLen);
        byte[] stored = Arrays.copyOfRange(p.array(), (int) payloadLen, (int) payloadLen + HASH);
        if (!Arrays.equals(stored, hash(all, all.length))) {
            return new Result(Read.CORRUPT, null, "record hash mismatch");
        }
        Decoded d = new Decoded(kind, flags, sequence, prev, retry, request, Arrays.copyOfRange(p.array(), 0, (int) payloadLen),
                stored, offset, HEADER + payloadLen + HASH);
        if ((flags & ~KNOWN_FLAGS) != 0 || (kind != KIND_ENTRY && kind != KIND_MARKER)) {
            return new Result(Read.UNKNOWN_CRITICAL, d, "unknown record flags or kind");
        }
        return new Result(Read.OK, d, null);
    }

    private static void readFully(FileChannel ch, ByteBuffer b, long at) throws IOException {
        long pos = at;
        while (b.hasRemaining()) {
            int n = ch.read(b, pos);
            if (n < 0) {
                throw new IOException("unexpected end of file");
            }
            pos += n;
        }
    }
}
