package org.dynamisengine.literarynlp.burrtoken;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class GgufTokenizerReaderTest {

    private final Path dir = LocalFiles.scratchDir(getClass().getSimpleName());

    @Test
    void readsTheGpt2TestVocabulary() throws IOException {
        GgufTokenizerData d = GgufTokenizerReader.read(LocalFiles.vocab("gpt-2"));
        assertEquals(3, d.ggufVersion());
        assertEquals("gpt2", d.model());
        assertEquals("gpt-2", d.pre());
        assertEquals("gpt2/gpt-2", d.family());
        assertEquals(50_257, d.vocabularySize());
        assertEquals(50_257, d.tokenTypes().size());
        assertEquals(50_000, d.merges().size());
        assertEquals(50_256, d.bosTokenId());
        assertEquals(50_256, d.eosTokenId());
        assertEquals("<|endoftext|>", d.tokens().get(50_256));
        assertEquals("Ġ t", d.merges().getFirst());
    }

    @Test
    void readsTheLlama3TestVocabulary() throws IOException {
        GgufTokenizerData d = GgufTokenizerReader.read(LocalFiles.vocab("llama-bpe"));
        assertEquals("gpt2/llama-bpe", d.family());
        assertEquals(128_256, d.vocabularySize());
        assertEquals(280_147, d.merges().size());
        assertEquals("<|begin_of_text|>", d.tokens().get(128_000));
        assertEquals(3, d.tokenTypes().get(128_000));
        assertEquals(128_000, d.bosTokenId());
    }

    @Test
    void readsWordPieceAndSentencePieceMetadataWithoutJudgingIt() throws IOException {
        GgufTokenizerData bert = GgufTokenizerReader.read(LocalFiles.vocab("bert-bge"));
        assertEquals("bert/bert-bge", bert.family());
        assertEquals(-1, bert.bosTokenId());
        assertTrue(bert.merges().isEmpty());
        assertEquals(101L, bert.namedTokenIds().get("cls_token_id"));
        GgufTokenizerData spm = GgufTokenizerReader.read(LocalFiles.vocab("llama-spm"));
        assertEquals("llama/default", spm.family());
        assertEquals(Map.of("add_bos_token", true, "add_eos_token", false), spm.flags());
    }

    @Test
    void readsEveryValueTypeAndSkipsWhatItDoesNotNeed() throws IOException {
        Gguf g = new Gguf(3);
        g.kv("general.architecture", 8, s("test"));
        g.kv("general.some_float", 6, f32(1.5f));
        g.kv("general.counts", 9, cat(i32(4), i64(3), i32(1), i32(2), i32(3)));
        g.kv("general.nested", 9, cat(i32(9), i64(2), i32(0), i64(2), new byte[] {1, 2}, i32(8), i64(1), s("x")));
        g.kv("general.doubles", 9, cat(i32(12), i64(2), new byte[16]));
        g.kv("tokenizer.ggml.model", 8, s("gpt2"));
        g.kv("tokenizer.ggml.pre", 8, s("gpt-2"));
        g.kv("tokenizer.ggml.tokens", 9, cat(i32(8), i64(3), s("a"), s("b"), s("ab")));
        g.kv("tokenizer.ggml.token_type", 9, cat(i32(5), i64(3), i32(1), i32(1), i32(1)));
        g.kv("tokenizer.ggml.scores", 9, cat(i32(6), i64(3), new byte[12]));
        g.kv("tokenizer.ggml.merges", 9, cat(i32(8), i64(1), s("a b")));
        g.kv("tokenizer.ggml.bos_token_id", 4, i32(2));
        g.kv("tokenizer.ggml.eos_token_id", 10, i64(1));
        g.kv("tokenizer.ggml.padding_token_id", 0, new byte[] {0});
        g.kv("tokenizer.ggml.add_bos_token", 7, new byte[] {0});
        g.kv("tokenizer.chat_template", 8, s("{{ x }}"));
        GgufTokenizerData d = GgufTokenizerReader.read(g.write(dir.resolve("all.gguf")));
        assertEquals("test", d.architecture());
        assertNull(d.name());
        assertEquals(List.of("a", "b", "ab"), d.tokens());
        assertEquals(List.of(1, 1, 1), d.tokenTypes());
        assertEquals(List.of("a b"), d.merges());
        assertEquals(2, d.bosTokenId());
        assertEquals(1, d.eosTokenId());
        assertEquals(Map.of("add_bos_token", false), d.flags());
        assertEquals(Map.of("padding_token_id", 0L), d.namedTokenIds());
    }

    @Test
    void readsLongStringsAcrossBufferRefills() throws IOException {
        String big = "é".repeat(100_000);
        Gguf g = new Gguf(3);
        g.kv("general.big", 8, s(big));
        g.kv("tokenizer.ggml.model", 8, s("gpt2"));
        g.kv("general.name", 8, s(big));
        g.kv("tokenizer.ggml.tokens", 9, cat(i32(8), i64(1), s(big)));
        GgufTokenizerData d = GgufTokenizerReader.read(g.write(dir.resolve("big.gguf")));
        assertEquals(big, d.name());
        assertEquals(big, d.tokens().getFirst());
        assertTrue(d.tokenTypes().isEmpty());
        assertNull(d.pre());
    }

    @Test
    void refusesWhatIsNotWellFormed() throws IOException {
        assertRefused(new byte[] {'G', 'G', 'U', 'X', 3, 0, 0, 0}, "magic");
        Gguf v1 = new Gguf(1);
        assertRefused(v1.bytes(), "version 1");

        Gguf duplicate = minimal();
        duplicate.kv("tokenizer.ggml.model", 8, s("gpt2"));
        assertRefused(duplicate.bytes(), "duplicate key");

        Gguf noModel = new Gguf(3);
        noModel.kv("tokenizer.ggml.tokens", 9, cat(i32(8), i64(1), s("a")));
        assertRefused(noModel.bytes(), "no tokenizer.ggml.model");

        Gguf wrongType = new Gguf(3);
        wrongType.kv("tokenizer.ggml.model", 4, i32(7));
        assertRefused(wrongType.bytes(), "has type 4");

        Gguf hugeArray = minimal();
        hugeArray.kv("tokenizer.ggml.merges", 9, cat(i32(8), i64(1L << 40)));
        assertRefused(hugeArray.bytes(), "claims");

        Gguf hugeString = new Gguf(3);
        hugeString.kv("tokenizer.ggml.model", 8, i64(1L << 33));
        assertRefused(hugeString.bytes(), "impossible");

        Gguf badUtf8 = new Gguf(3);
        badUtf8.kv("tokenizer.ggml.model", 8, cat(i64(2), new byte[] {(byte) 0xC3, 0x28}));
        assertRefused(badUtf8.bytes(), "UTF-8");

        Gguf badBool = minimal();
        badBool.kv("tokenizer.ggml.add_bos_token", 7, new byte[] {2});
        assertRefused(badBool.bytes(), "boolean");

        Gguf unknownType = minimal();
        unknownType.kv("general.mystery", 13, new byte[4]);
        assertRefused(unknownType.bytes(), "unknown GGUF value type");

        Gguf mismatch = minimal();
        mismatch.kv("tokenizer.ggml.token_type", 9, cat(i32(5), i64(2), i32(1), i32(1)));
        assertRefused(mismatch.bytes(), "token types");

        byte[] whole = minimal().bytes();
        assertRefused(Arrays.copyOf(whole, 30), "ends inside");
        for (int cut = 1; cut < whole.length; cut++) {
            assertRefused(Arrays.copyOf(whole, cut), "");
        }
    }

    private void assertRefused(byte[] bytes, String messagePart) throws IOException {
        Path p = Files.write(dir.resolve("bad-" + System.nanoTime() + ".gguf"), bytes);
        GgufFormatException e = assertThrows(GgufFormatException.class, () -> GgufTokenizerReader.read(p));
        assertTrue(e.getMessage().contains(messagePart), () -> "message was: " + e.getMessage());
    }

    private static Gguf minimal() {
        Gguf g = new Gguf(3);
        g.kv("tokenizer.ggml.model", 8, s("gpt2"));
        g.kv("tokenizer.ggml.tokens", 9, cat(i32(8), i64(1), s("a")));
        return g;
    }

    /** A tiny GGUF writer: header, then key-value pairs, no tensors. */
    private static final class Gguf {
        private final int version;
        private final ByteArrayOutputStream kvs = new ByteArrayOutputStream();
        private long count;

        Gguf(int version) {
            this.version = version;
        }

        void kv(String key, int type, byte[] value) {
            kvs.writeBytes(s(key));
            kvs.writeBytes(i32(type));
            kvs.writeBytes(value);
            count++;
        }

        byte[] bytes() {
            return cat(new byte[] {'G', 'G', 'U', 'F'}, i32(version), i64(0), i64(count), kvs.toByteArray());
        }

        Path write(Path p) throws IOException {
            return Files.write(p, bytes());
        }
    }

    private static byte[] s(String text) {
        byte[] b = text.getBytes(StandardCharsets.UTF_8);
        return cat(i64(b.length), b);
    }

    private static byte[] i32(int v) {
        return ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array();
    }

    private static byte[] i64(long v) {
        return ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putLong(v).array();
    }

    private static byte[] f32(float v) {
        return ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putFloat(v).array();
    }

    private static byte[] cat(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] p : parts) {
            out.writeBytes(p);
        }
        return out.toByteArray();
    }
}
