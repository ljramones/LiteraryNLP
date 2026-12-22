package org.dynamisengine.literarynlp.burrtoken;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Families without exact parity are refused, with a reason, and never counted some other way. */
class RefusalTest {

    private final Path dir = LocalFiles.scratchDir(getClass().getSimpleName());

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "bert-bge  | bert/bert-bge   | WordPiece",
        "llama-spm | llama/default   | SentencePiece",
        "phi-3     | llama/default   | SentencePiece",
        "qwen35    | gpt2/qwen35     | refuses by name",
        "starcoder | gpt2/starcoder  | refuses by name",
        "llama-bpe | gpt2/llama-bpe  | <|eom_id|>",
        "aquila    | gpt2/(none)     | names no pre-tokenizer",
        "gpt-neox  | gpt2/(none)     | names no pre-tokenizer",
        "baichuan  | llama/(none)    | SentencePiece",
        "nomic-bert-moe | t5/default | Unigram"})
    void refusesWithAReason(String name, String family, String reasonPart) throws IOException {
        Path gguf = LocalFiles.vocab(name);
        TokenizerRefusedException e = assertThrows(TokenizerRefusedException.class, () -> BurrTokenCounter.open(gguf));
        assertEquals(family, e.family());
        assertTrue(e.reason().contains(reasonPart), e::reason);
        assertTrue(e.getMessage().startsWith("native tokenizer required for " + family));

        ModelTokenCounter counter = BurrTokenCounter.openOrUnavailable(gguf);
        assertTrue(counter.tokenizerId().isEmpty());
        ModelTokenCounter.Unavailable u = assertInstanceOf(ModelTokenCounter.Unavailable.class,
                counter.count("Mara Quill reached Harrowgate."));
        assertTrue(u.reason().contains(reasonPart));
    }

    @Test
    void familiesBurrTokenSupportsButThatWereNotVerifiedHereAreRefused() {
        for (String pre : List.of("smollm", "gpt-4o")) {
            TokenizerFamilies.Family f = TokenizerFamilies.classify("gpt2", pre);
            assertEquals(TokenizerFamilies.Status.NATIVE_TOKENIZER_REQUIRED, f.status());
            assertTrue(f.reason().contains("not verified"), f::reason);
        }
        assertFalse(TokenizerFamilies.classify("gpt2", null).counts());
        assertTrue(TokenizerFamilies.classify("t5", "default").reason().contains("Unigram"));
        assertTrue(TokenizerFamilies.classify("gemma4", null).reason().contains("gemma4"));
    }

    @Test
    void aReferencePairThatDisagreesNextToTheFileIsARefusal() throws IOException {
        Path real = LocalFiles.vocabWithReference("gpt-2");
        Path linked = Files.createSymbolicLink(dir.resolve(real.getFileName()), real);
        Files.createSymbolicLink(LlamaCppReference.inputFile(linked), LlamaCppReference.inputFile(real));
        List<String> lines = Files.readAllLines(LlamaCppReference.outputFile(real));
        lines.set(11, " 15496 996");
        Files.write(LlamaCppReference.outputFile(linked), lines);
        TokenizerRefusedException e = assertThrows(TokenizerRefusedException.class,
                () -> BurrTokenCounter.open(linked));
        assertTrue(e.reason().contains("45/46 exact") && e.reason().contains("#11 \"Hello world\""), e::reason);
    }

    @Test
    void unreadableFilesAreUnavailableNotGuessed() throws IOException {
        Path junk = Files.writeString(dir.resolve("junk.gguf"), "not a model");
        ModelTokenCounter counter = BurrTokenCounter.openOrUnavailable(junk);
        assertTrue(counter.tokenizerId().isEmpty());
        assertTrue(((ModelTokenCounter.Unavailable) counter.count("x")).reason().contains("bad magic"));
        assertThrows(GgufFormatException.class, () -> BurrTokenCounter.open(junk));
    }
}
