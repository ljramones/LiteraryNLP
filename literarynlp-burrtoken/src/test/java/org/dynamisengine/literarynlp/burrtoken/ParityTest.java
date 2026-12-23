package org.dynamisengine.literarynlp.burrtoken;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.dynamisengine.burrtoken.Tokenizer;
import org.dynamisengine.burrtoken.TokenizerFailure;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * BurrToken against llama.cpp's reference token ids, exactly, for every family BurrToken claims that has a local
 * reference pair; and refusal of every other reference vocabulary. Runs on the scalar path and, in the
 * {@code vector-path} surefire execution, on the Vector API path.
 */
class ParityTest {
    private static final boolean VECTOR = Boolean.getBoolean("burrtoken.expectVector");
    private static final Map<String, String> TABLE = new TreeMap<>();

    @ParameterizedTest
    @ValueSource(strings = {"gpt-2", "qwen2"})
    void matchesTheReferenceExactly(String name) throws IOException {
        Path gguf = LocalFiles.vocabWithReference(name);
        BurrTokenCounter counter = BurrTokenCounter.open(gguf);
        Tokenizer tokenizer = Tokenizer.prepare(BurrTokenDefinitions.from(GgufTokenizerReader.read(gguf)));
        ParityReport report = ParityCheck.run(counter.family().label(), tokenizer, LlamaCppReference.read(gguf));
        TABLE.put(name, report.summary());
        assertEquals(46, report.cases());
        assertTrue(report.isExact(), report::summary);
        assertEquals(report.cases(), report.bytesRoundTrip(), "token bytes must reproduce every input");
        assertEquals(report, counter.localParity().orElseThrow(), "open() ran the same check on the same pair");
        assertEquals(expectedPath(name), report.encoderPath());
    }

    @Test
    void theLlama3ReferenceVocabularyIsRefusedByBurrToken() throws IOException {
        Path gguf = LocalFiles.vocabWithReference("llama-bpe");
        RuntimeException direct = assertThrows(RuntimeException.class,
                () -> Tokenizer.prepare(BurrTokenDefinitions.from(GgufTokenizerReader.read(gguf))));
        assertEquals(TokenizerFailure.Code.INVALID_DEFINITION, assertInstanceOf(TokenizerFailure.class, direct).code());
        TokenizerRefusedException e = assertThrows(TokenizerRefusedException.class, () -> BurrTokenCounter.open(gguf));
        assertTrue(e.reason().contains("INVALID_DEFINITION") && e.reason().contains("<|eom_id|>"), e::getMessage);
        TABLE.put("llama-bpe (ggml-vocab-llama-bpe, Llama 3)", "refused by BurrToken: " + e.reason());
    }

    @Test
    void llama32MatchesTheLlama3ReferenceWhoseOrdinaryVocabularyItShares() throws IOException {
        Path reference = LocalFiles.vocabWithReference("llama-bpe");
        Path llama32 = LocalFiles.llama32();
        GgufTokenizerData llama3 = GgufTokenizerReader.read(reference);
        GgufTokenizerData llama32Data = GgufTokenizerReader.read(llama32);

        // The reference ids carry over only if everything that decides them without special parsing is identical:
        // pre-tokenizer, the ordinary tokens and their types, and the merges. Only control-token names may differ.
        assertEquals("gpt2/llama-bpe", llama32Data.family());
        assertEquals(llama3.vocabularySize(), llama32Data.vocabularySize());
        assertEquals(llama3.merges(), llama32Data.merges());
        assertEquals(llama3.tokenTypes(), llama32Data.tokenTypes());
        int differing = 0;
        for (int id = 0; id < llama3.vocabularySize(); id++) {
            if (!llama3.tokens().get(id).equals(llama32Data.tokens().get(id))) {
                differing++;
                assertEquals(3, llama32Data.tokenTypes().get(id), "only control tokens may differ, not id " + id);
            }
        }
        assertEquals(llama3.tokens().subList(0, 128_000), llama32Data.tokens().subList(0, 128_000));
        assertTrue(differing > 0 && differing <= 256, "differing control names: " + differing);

        BurrTokenCounter counter = LocalFiles.counter(llama32);
        Tokenizer tokenizer = Tokenizer.prepare(BurrTokenDefinitions.from(llama32Data));
        ParityReport report = ParityCheck.run("gpt2/llama-bpe", tokenizer, LlamaCppReference.read(reference));
        TABLE.put("llama-bpe (Llama 3.2 1B vocabulary)", report.summary() + "; " + differing
                + " control-token names differ from the reference vocabulary");
        assertTrue(report.isExact(), report::summary);
        assertEquals(report.cases(), report.bytesRoundTrip());
        assertEquals(counter.tokenizerId().orElseThrow(), report.definitionId());
        assertEquals(expectedPath("llama-bpe"), report.encoderPath());
    }

    @Test
    void everyOtherReferenceVocabularyIsRefused() throws IOException {
        assumeTrue(LocalFiles.vocabDir() != null && Files.isDirectory(LocalFiles.vocabDir()),
                "llama.cpp models folder not configured or not found");
        Set<String> counted = Set.of("ggml-vocab-gpt-2.gguf", "ggml-vocab-qwen2.gguf", "ggml-vocab-llama-bpe.gguf");
        List<Path> others;
        try (Stream<Path> files = Files.list(LocalFiles.vocabDir())) {
            others = files.filter(p -> p.getFileName().toString().endsWith(".gguf"))
                    .filter(LlamaCppReference::exists)
                    .filter(p -> !counted.contains(p.getFileName().toString()))
                    .sorted().toList();
        }
        assumeTrue(!others.isEmpty(), "no other reference vocabularies found");
        List<String> failures = new ArrayList<>();
        for (Path gguf : others) {
            GgufTokenizerData data = GgufTokenizerReader.read(gguf);
            TokenizerFamilies.Family family = TokenizerFamilies.classify(data.model(), data.pre());
            assertFalse(family.counts(), data.family());
            TokenizerRefusedException e = assertThrows(TokenizerRefusedException.class, () -> BurrTokenCounter.open(gguf));
            assertEquals(data.family(), e.family());
            // BurrToken refuses these too, by name; the table is not the only guard.
            try {
                Tokenizer.prepare(BurrTokenDefinitions.from(data));
                failures.add(data.family() + " was accepted by BurrToken");
            } catch (RuntimeException expected) {
                assertEquals(TokenizerFailure.Code.UNSUPPORTED_RULE,
                        assertInstanceOf(TokenizerFailure.class, expected).code());
            }
            String file = gguf.getFileName().toString();
            TABLE.put(file.substring("ggml-vocab-".length(), file.length() - ".gguf".length()) + " (" + data.family()
                    + ")", "native tokenizer required: " + family.reason());
        }
        assertEquals(List.of(), failures);
    }

    @Test
    void theExactParityTableIsBackedByThisTest() {
        Set<String> exact = TokenizerFamilies.known().stream().filter(TokenizerFamilies.Family::counts)
                .map(TokenizerFamilies.Family::label).collect(Collectors.toSet());
        assertEquals(Set.of("gpt2/gpt-2", "gpt2/qwen2", "gpt2/llama-bpe"), exact);
        for (String unverified : List.of("smollm", "gpt-4o")) {
            assertFalse(TokenizerFamilies.classify("gpt2", unverified).counts(), unverified);
        }
    }

    private static String expectedPath(String name) {
        if (name.equals("qwen2")) {
            return "REFERENCE";
        }
        return VECTOR ? "VECTOR" : "SCALAR";
    }

    @AfterAll
    static void writeTable() throws IOException {
        if (TABLE.isEmpty()) {
            return;
        }
        StringBuilder b = new StringBuilder("BurrToken parity, " + (VECTOR ? "Vector API" : "scalar") + " path\n");
        TABLE.forEach((k, v) -> b.append(k).append(": ").append(v).append('\n'));
        System.out.print(b);
        Path out = Path.of("target", "burrtoken-parity-" + (VECTOR ? "vector" : "scalar") + ".txt");
        Files.createDirectories(out.getParent());
        Files.writeString(out, b);
    }
}
