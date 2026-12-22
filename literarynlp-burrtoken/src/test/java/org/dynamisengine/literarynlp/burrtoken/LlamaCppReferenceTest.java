package org.dynamisengine.literarynlp.burrtoken;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class LlamaCppReferenceTest {

    private final Path dir = LocalFiles.scratchDir(getClass().getSimpleName());

    @Test
    void splitsInputsAsTestTokenizer0Does() {
        String sep = LlamaCppReference.SEPARATOR;
        assertEquals(List.of("a", "", " "), LlamaCppReference.splitInputs("a" + sep + sep + " " + sep));
        assertEquals(List.of("a", "tail"), LlamaCppReference.splitInputs("a" + sep + "tail"));
        assertEquals(List.of("\n", "x\n"), LlamaCppReference.splitInputs("\n" + sep + "x\n" + sep));
        assertEquals(List.of(), LlamaCppReference.splitInputs(""));
    }

    @Test
    void readsLinesAsGetlineDoes() {
        assertEquals(List.of(" 1 2", "", " 3"), LlamaCppReference.lines(" 1 2\n\n 3\n"));
        assertEquals(List.of(" 1", " 2"), LlamaCppReference.lines(" 1\n 2"));
    }

    @Test
    void readsTheGpt2ReferencePair() throws IOException {
        List<ReferenceCase> cases = LlamaCppReference.read(LocalFiles.vocabWithReference("gpt-2"));
        assertEquals(46, cases.size());
        assertEquals("ied 4 ½ months", cases.getFirst().text());
        assertEquals("", cases.get(2).text());
        assertEquals(List.of(), cases.get(2).expectedIds());
        assertEquals(" ", cases.get(3).text());
        assertEquals(List.of(220), cases.get(3).expectedIds());
        assertEquals("Hello world", cases.get(11).text());
        assertEquals(List.of(15496, 995), cases.get(11).expectedIds());
    }

    @Test
    void refusesPairsThatDisagree() throws IOException {
        Path gguf = dir.resolve("x.gguf");
        Files.writeString(LlamaCppReference.inputFile(gguf), "a" + LlamaCppReference.SEPARATOR + "b"
                + LlamaCppReference.SEPARATOR);
        Files.writeString(LlamaCppReference.outputFile(gguf), " 1\n");
        assertThrows(IOException.class, () -> LlamaCppReference.read(gguf));
        Files.writeString(LlamaCppReference.outputFile(gguf), " 1\n 2 x\n");
        assertThrows(IOException.class, () -> LlamaCppReference.read(gguf));
    }
}
