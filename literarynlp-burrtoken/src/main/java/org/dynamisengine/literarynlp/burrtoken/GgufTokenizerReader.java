package org.dynamisengine.literarynlp.burrtoken;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.CharBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Reads the tokenizer metadata of a GGUF file (format versions 2 and 3): the header and the {@code tokenizer.ggml.*}
 * keys, plus {@code general.architecture} and {@code general.name}. Every other value, and all tensor information and
 * data, is skipped without being loaded, so a multi-gigabyte model file costs only its metadata.
 *
 * <p>The reader is strict: little-endian only, every length is checked against the file size before anything is
 * allocated, strings must be well-formed UTF-8, duplicate keys and unknown value types are refused, and a key of the
 * wrong type is an error rather than a guess.
 */
public final class GgufTokenizerReader {
    /** {@code "GGUF"} read as a little-endian 32-bit integer. */
    private static final int MAGIC = 0x46554747;
    private static final String PREFIX = "tokenizer.ggml.";
    private static final long MAX_KEYS = 1L << 20;
    private static final int MAX_STRING_BYTES = 64 << 20;
    private static final int MAX_ARRAY_DEPTH = 4;

    private static final int UINT8 = 0;
    private static final int INT8 = 1;
    private static final int UINT16 = 2;
    private static final int INT16 = 3;
    private static final int UINT32 = 4;
    private static final int INT32 = 5;
    private static final int FLOAT32 = 6;
    private static final int BOOL = 7;
    private static final int STRING = 8;
    private static final int ARRAY = 9;
    private static final int UINT64 = 10;
    private static final int INT64 = 11;
    private static final int FLOAT64 = 12;

    private GgufTokenizerReader() {
    }

    /**
     * Reads the tokenizer metadata of a GGUF file.
     *
     * @param path the GGUF file
     * @return the metadata, exactly as stored
     * @throws GgufFormatException if the file is not GGUF v2/v3 or its tokenizer metadata is malformed or missing
     * @throws IOException         if the file cannot be read
     */
    public static GgufTokenizerData read(Path path) throws IOException {
        try (FileChannel channel = FileChannel.open(path, StandardOpenOption.READ)) {
            return read(new Input(channel));
        }
    }

    private static GgufTokenizerData read(Input in) throws IOException {
        if (in.i32() != MAGIC) {
            throw new GgufFormatException("not a GGUF file (bad magic)");
        }
        int version = in.i32();
        if (version != 2 && version != 3) {
            throw new GgufFormatException("unsupported GGUF version " + version + " (2 and 3 are read)");
        }
        long tensorCount = in.i64();
        long keyCount = in.i64();
        if (tensorCount < 0 || keyCount < 0 || keyCount > MAX_KEYS) {
            throw new GgufFormatException("implausible header counts: tensors " + tensorCount + ", keys " + keyCount);
        }
        String architecture = null;
        String name = null;
        String model = null;
        String pre = null;
        List<String> tokens = null;
        List<Integer> tokenTypes = List.of();
        List<String> merges = List.of();
        int bos = -1;
        int eos = -1;
        Map<String, Boolean> flags = new TreeMap<>();
        Map<String, Long> namedIds = new TreeMap<>();
        Set<String> seen = new HashSet<>();
        for (long k = 0; k < keyCount; k++) {
            long keyAt = in.position();
            String key = in.string();
            if (!seen.add(key)) {
                throw new GgufFormatException("duplicate key " + key + " at byte " + keyAt);
            }
            int type = in.i32();
            switch (key) {
                case "general.architecture" -> architecture = in.stringValue(key, type);
                case "general.name" -> name = in.stringValue(key, type);
                case PREFIX + "model" -> model = in.stringValue(key, type);
                case PREFIX + "pre" -> pre = in.stringValue(key, type);
                case PREFIX + "tokens" -> tokens = in.stringArray(key, type);
                case PREFIX + "token_type" -> tokenTypes = in.intArray(key, type);
                case PREFIX + "merges" -> merges = in.stringArray(key, type);
                case PREFIX + "bos_token_id" -> bos = in.tokenId(key, type);
                case PREFIX + "eos_token_id" -> eos = in.tokenId(key, type);
                default -> {
                    if (key.startsWith(PREFIX) && type == BOOL) {
                        flags.put(key.substring(PREFIX.length()), in.bool());
                    } else if (key.startsWith(PREFIX) && key.endsWith("_token_id") && isInteger(type)) {
                        namedIds.put(key.substring(PREFIX.length()), in.integer(type));
                    } else {
                        in.skipValue(type, 0);
                    }
                }
            }
        }
        if (model == null) {
            throw new GgufFormatException("no " + PREFIX + "model key: the file has no tokenizer");
        }
        if (tokens == null) {
            throw new GgufFormatException("no " + PREFIX + "tokens key");
        }
        if (!tokenTypes.isEmpty() && tokenTypes.size() != tokens.size()) {
            throw new GgufFormatException(tokens.size() + " tokens but " + tokenTypes.size() + " token types");
        }
        return new GgufTokenizerData(version, architecture, name, model, pre, tokens, tokenTypes, merges,
                bos, eos, flags, namedIds);
    }

    private static boolean isInteger(int type) {
        return switch (type) {
            case UINT8, INT8, UINT16, INT16, UINT32, INT32, UINT64, INT64 -> true;
            default -> false;
        };
    }

    /** Buffered little-endian reads over a file channel, with every length checked against the file size. */
    private static final class Input {
        private final FileChannel channel;
        private final long size;
        private final ByteBuffer buffer = ByteBuffer.allocate(1 << 16).order(ByteOrder.LITTLE_ENDIAN);
        private final CharsetDecoder utf8 = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT);
        /** File position of {@code buffer[0]}. */
        private long bufferStart;

        Input(FileChannel channel) throws IOException {
            this.channel = channel;
            this.size = channel.size();
            buffer.limit(0);
        }

        long position() {
            return bufferStart + buffer.position();
        }

        private void need(int n) throws IOException {
            if (buffer.remaining() >= n) {
                return;
            }
            long at = position();
            if (at + n > size) {
                throw new GgufFormatException("file ends inside a value at byte " + at);
            }
            buffer.compact();
            bufferStart = at;
            while (buffer.position() < n) {
                int read = channel.read(buffer, bufferStart + buffer.position());
                if (read < 0) {
                    throw new GgufFormatException("file ends inside a value at byte " + at);
                }
            }
            buffer.flip();
        }

        private void skip(long n) throws IOException {
            long at = position();
            if (n < 0 || n > size - at) {
                throw new GgufFormatException("value at byte " + at + " runs past the end of the file");
            }
            if (n <= buffer.remaining()) {
                buffer.position(buffer.position() + (int) n);
            } else {
                bufferStart = at + n;
                buffer.clear();
                buffer.limit(0);
            }
        }

        int i32() throws IOException {
            need(4);
            return buffer.getInt();
        }

        long i64() throws IOException {
            need(8);
            return buffer.getLong();
        }

        boolean bool() throws IOException {
            need(1);
            byte b = buffer.get();
            if (b != 0 && b != 1) {
                throw new GgufFormatException("boolean byte " + b + " at byte " + (position() - 1));
            }
            return b == 1;
        }

        /** A length-prefixed string, checked before allocation and decoded strictly. */
        String string() throws IOException {
            long at = position();
            long length = i64();
            if (length < 0 || length > size - position() || length > MAX_STRING_BYTES) {
                throw new GgufFormatException("string length " + length + " at byte " + at + " is impossible here");
            }
            byte[] bytes = new byte[(int) length];
            int done = 0;
            while (done < bytes.length) {
                if (!buffer.hasRemaining()) {
                    need(Math.min(buffer.capacity(), bytes.length - done));
                }
                int take = Math.min(buffer.remaining(), bytes.length - done);
                buffer.get(bytes, done, take);
                done += take;
            }
            try {
                CharBuffer chars = utf8.reset().decode(ByteBuffer.wrap(bytes));
                return chars.toString();
            } catch (CharacterCodingException e) {
                throw new GgufFormatException("string at byte " + at + " is not well-formed UTF-8");
            }
        }

        String stringValue(String key, int type) throws IOException {
            expect(key, type, STRING);
            return string();
        }

        long integer(int type) throws IOException {
            return switch (type) {
                case UINT8 -> {
                    need(1);
                    yield buffer.get() & 0xFFL;
                }
                case INT8 -> {
                    need(1);
                    yield buffer.get();
                }
                case UINT16 -> {
                    need(2);
                    yield buffer.getShort() & 0xFFFFL;
                }
                case INT16 -> {
                    need(2);
                    yield buffer.getShort();
                }
                case UINT32 -> i32() & 0xFFFF_FFFFL;
                case INT32 -> i32();
                case UINT64 -> {
                    long v = i64();
                    if (v < 0) {
                        throw new GgufFormatException("unsigned 64-bit value above 2^63 at byte " + (position() - 8));
                    }
                    yield v;
                }
                case INT64 -> i64();
                default -> throw new GgufFormatException("expected an integer type, found type " + type);
            };
        }

        int tokenId(String key, int type) throws IOException {
            if (!isInteger(type)) {
                throw new GgufFormatException(key + " has type " + type + ", not an integer");
            }
            long v = integer(type);
            if (v < -1 || v > Integer.MAX_VALUE) {
                throw new GgufFormatException(key + " = " + v + " is not a token id");
            }
            return (int) v;
        }

        /** Header of an array: its element type and a count checked against the bytes left in the file. */
        private long arrayHeader(String key, int elementType) throws IOException {
            long at = position();
            long count = i64();
            long minimum = elementSize(elementType);
            if (minimum < 0) {
                minimum = elementType == STRING ? 8 : 12;
            }
            if (count < 0 || count > Integer.MAX_VALUE - 8 || count * minimum > size - position()) {
                throw new GgufFormatException("array " + key + " at byte " + at + " claims " + count + " elements");
            }
            return count;
        }

        List<String> stringArray(String key, int type) throws IOException {
            expect(key, type, ARRAY);
            int elementType = i32();
            if (elementType != STRING) {
                throw new GgufFormatException(key + " is an array of type " + elementType + ", not of strings");
            }
            int count = (int) arrayHeader(key, elementType);
            List<String> out = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                out.add(string());
            }
            return out;
        }

        List<Integer> intArray(String key, int type) throws IOException {
            expect(key, type, ARRAY);
            int elementType = i32();
            if (!isInteger(elementType)) {
                throw new GgufFormatException(key + " is an array of type " + elementType + ", not of integers");
            }
            int count = (int) arrayHeader(key, elementType);
            List<Integer> out = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                long v = integer(elementType);
                if (v < Integer.MIN_VALUE || v > Integer.MAX_VALUE) {
                    throw new GgufFormatException(key + "[" + i + "] = " + v + " does not fit an int");
                }
                out.add((int) v);
            }
            return out;
        }

        void skipValue(int type, int depth) throws IOException {
            long fixed = elementSize(type);
            if (fixed > 0) {
                skip(fixed);
            } else if (type == STRING) {
                long at = position();
                long length = i64();
                if (length < 0) {
                    throw new GgufFormatException("negative string length at byte " + at);
                }
                skip(length);
            } else if (type == ARRAY) {
                if (depth >= MAX_ARRAY_DEPTH) {
                    throw new GgufFormatException("arrays nested deeper than " + MAX_ARRAY_DEPTH);
                }
                int elementType = i32();
                long count = arrayHeader("(skipped)", elementType);
                long each = elementSize(elementType);
                if (each > 0) {
                    skip(count * each);
                } else {
                    for (long i = 0; i < count; i++) {
                        skipValue(elementType, depth + 1);
                    }
                }
            } else {
                throw new GgufFormatException("unknown GGUF value type " + type + " at byte " + (position() - 4));
            }
        }

        private static long elementSize(int type) {
            return switch (type) {
                case UINT8, INT8, BOOL -> 1;
                case UINT16, INT16 -> 2;
                case UINT32, INT32, FLOAT32 -> 4;
                case UINT64, INT64, FLOAT64 -> 8;
                default -> -1;
            };
        }

        private static void expect(String key, int type, int wanted) throws GgufFormatException {
            if (type != wanted) {
                throw new GgufFormatException(key + " has type " + type + ", expected " + wanted);
            }
        }
    }
}
