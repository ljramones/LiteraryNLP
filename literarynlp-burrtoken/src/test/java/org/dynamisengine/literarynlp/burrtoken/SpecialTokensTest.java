package org.dynamisengine.literarynlp.burrtoken;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.text.Normalizer;
import org.dynamisengine.burrtoken.EncodeOptions;
import org.dynamisengine.burrtoken.Tokenizer;
import org.dynamisengine.burrtoken.TokenizerDefinition;
import org.dynamisengine.burrtoken.TokenizerFailure;
import org.junit.jupiter.api.Test;

/** BOS and special tokens under BurrToken's options, normalisation, decoding and refusal of malformed text. */
class SpecialTokensTest {

    private static Tokenizer tokenizer(Path gguf) throws IOException {
        return Tokenizer.prepare(BurrTokenDefinitions.from(GgufTokenizerReader.read(gguf)));
    }

    @Test
    void rawPrependsBosButCountingDoesNot() throws IOException {
        Tokenizer llama = tokenizer(LocalFiles.llama32());
        assertEquals(128_000, llama.bosTokenId());
        assertEquals(128_009, llama.eosTokenId());
        assertTrue(EncodeOptions.RAW.addBos() && !EncodeOptions.RAW.parseSpecial());
        assertArrayEquals(new int[] {128_000, 9906}, llama.encode("Hello", EncodeOptions.RAW));
        assertArrayEquals(new int[] {9906}, llama.encode("Hello", BurrTokenCounter.COUNT_OPTIONS));
        assertEquals(new ModelTokenCounter.Count(1, llama.definitionId()),
                LocalFiles.counter(LocalFiles.llama32()).count("Hello"));
        assertEquals(new ModelTokenCounter.Count(0, llama.definitionId()),
                LocalFiles.counter(LocalFiles.llama32()).count(""));
        // A BOS is never rendered as text, and an EOS is not appended under any option.
        assertEquals(0, llama.tokenBytes(128_000, false).length);
        assertEquals("<|begin_of_text|>", new String(llama.tokenBytes(128_000, true), StandardCharsets.UTF_8));
    }

    @Test
    void controlTokenNamesInATextAreOrdinaryTextWhenCounting() throws IOException {
        Tokenizer llama = tokenizer(LocalFiles.llama32());
        String text = "She wrote <|eot_id|> on the slate.";
        int[] parsed = llama.encode(text, new EncodeOptions(false, true));
        int[] counted = llama.encode(text, BurrTokenCounter.COUNT_OPTIONS);
        assertTrue(contains(parsed, 128_009), "parseSpecial turns the name into the control token");
        assertFalse(contains(counted, 128_009), "counting must not");
        assertTrue(counted.length > parsed.length);
        assertEquals(counted.length, ((ModelTokenCounter.Count) LocalFiles.counter(LocalFiles.llama32()).count(text))
                .tokens());

        Tokenizer gpt2 = tokenizer(LocalFiles.vocab("gpt-2"));
        assertArrayEquals(new int[] {50_256, 15_496}, gpt2.encode("Hello", EncodeOptions.RAW));
        assertFalse(contains(gpt2.encode("a<|endoftext|>", BurrTokenCounter.COUNT_OPTIONS), 50_256));
        assertTrue(contains(gpt2.encode("a<|endoftext|>", new EncodeOptions(false, true)), 50_256));
    }

    @Test
    void userDefinedTokensAreStillMatchedAsLlamaCppMatchesThem() throws IOException {
        // Qwen2's vocabulary has 290 user-defined tokens such as [PAD151646]; llama.cpp matches those in any text.
        BurrTokenCounter qwen = LocalFiles.counter(LocalFiles.vocab("qwen2"));
        assertEquals(1, ((ModelTokenCounter.Count) qwen.count("[PAD151646]")).tokens());
        assertEquals(151_646, qwen.subwords("[PAD151646]").ids()[0]);
        assertTrue(((ModelTokenCounter.Count) qwen.count("<|endoftext|>")).tokens() > 1, "a control name is text");
    }

    /**
     * Documents a BurrToken 1.1.0 behaviour this adapter avoids: a vocabulary that names no BOS (id -1, which
     * {@link TokenizerDefinition} accepts for the general families) still gets a BOS under {@code addBos}, as id -1.
     */
    @Test
    void addBosWithoutABosIdEmitsMinusOne() throws IOException {
        GgufTokenizerData d = GgufTokenizerReader.read(LocalFiles.vocab("gpt-2"));
        Tokenizer noBos = Tokenizer.prepare(new TokenizerDefinition(d.model(), d.pre(), d.flags(),
                d.tokens().toArray(String[]::new), d.tokenTypeArray(), d.merges().toArray(String[]::new), -1,
                d.eosTokenId()));
        assertArrayEquals(new int[] {-1, 15_496}, noBos.encode("Hello", EncodeOptions.RAW));
        assertArrayEquals(new int[] {15_496}, noBos.encode("Hello", BurrTokenCounter.COUNT_OPTIONS));
    }

    @Test
    void nothingIsNormalisedAndTokenBytesAreLossless() throws IOException {
        String nfc = "Zoë’s café";
        String nfd = Normalizer.normalize(nfc, Normalizer.Form.NFD);
        assertNotEquals(nfc, nfd);
        for (Path gguf : new Path[] {LocalFiles.vocab("gpt-2"), LocalFiles.vocab("qwen2"), LocalFiles.llama32()}) {
            Tokenizer t = tokenizer(gguf);
            int[] a = t.encode(nfc, BurrTokenCounter.COUNT_OPTIONS);
            int[] b = t.encode(nfd, BurrTokenCounter.COUNT_OPTIONS);
            assertFalse(java.util.Arrays.equals(a, b), "NFC and NFD must tokenize differently: no normalisation");
            assertArrayEquals(nfc.getBytes(StandardCharsets.UTF_8), ParityCheck.concatenatedBytes(t, a));
            assertArrayEquals(nfd.getBytes(StandardCharsets.UTF_8), ParityCheck.concatenatedBytes(t, b));
        }
    }

    @Test
    void decodeTidiesSpacesForGpt2AndLlamaButTokenBytesDoNot() throws IOException {
        String text = "How are you 😁 ? I'm fine , thanks .";
        Tokenizer gpt2 = tokenizer(LocalFiles.vocab("gpt-2"));
        Tokenizer llama = tokenizer(LocalFiles.llama32());
        Tokenizer qwen = tokenizer(LocalFiles.vocab("qwen2"));
        String tidied = "How are you 😁? I'm fine, thanks.";
        assertEquals(tidied, gpt2.decode(gpt2.encode(text, BurrTokenCounter.COUNT_OPTIONS), false));
        assertEquals(tidied, llama.decode(llama.encode(text, BurrTokenCounter.COUNT_OPTIONS), false));
        assertEquals(text, qwen.decode(qwen.encode(text, BurrTokenCounter.COUNT_OPTIONS), false));
        for (Tokenizer t : new Tokenizer[] {gpt2, llama, qwen}) {
            assertArrayEquals(text.getBytes(StandardCharsets.UTF_8),
                    ParityCheck.concatenatedBytes(t, t.encode(text, BurrTokenCounter.COUNT_OPTIONS)));
        }
    }

    @Test
    void malformedTextIsUnavailableNeverGuessed() throws IOException {
        BurrTokenCounter counter = LocalFiles.counter(LocalFiles.vocab("gpt-2"));
        ModelTokenCounter.Unavailable u = assertInstanceOf(ModelTokenCounter.Unavailable.class,
                counter.count("ok \uD800 then"));
        assertTrue(u.reason().contains("MALFORMED_INPUT at UTF16_INDEX 3"), u::reason);
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> counter.subwords("\uDC00"));
        assertTrue(e.getMessage().contains(TokenizerFailure.Code.MALFORMED_INPUT.name()));
    }

    private static boolean contains(int[] ids, int id) {
        for (int x : ids) {
            if (x == id) {
                return true;
            }
        }
        return false;
    }
}
