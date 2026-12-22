package org.dynamisengine.literarynlp.burrtoken;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.dynamisengine.burrtoken.EncodeOptions;
import org.dynamisengine.burrtoken.Tokenizer;
import org.dynamisengine.literarynlp.source.Paragraph;
import org.junit.jupiter.api.Test;

/**
 * A spot check of llama-bpe on literary text against llama.cpp itself: the pinned b12977 build's vocabulary-only
 * tokenizer oracle (a small program over llama.cpp's tokenizer API; the one used here is ExpressoInference's
 * {@code src/test/tokenizer/oracle.cpp}) encodes every dev-story paragraph,
 * the whole story and a few special-token texts with BOS on and off and special parsing on and off, then decodes
 * with special tokens hidden and shown. BurrToken must give the same ids and the same decoded bytes. This also
 * checks BOS under {@code EncodeOptions.RAW} (BOS on, special parsing off) against llama.cpp's own behaviour.
 */
class NativeLlamaCppTest {

    private static Path oracle() {
        Path p = LocalFiles.configured("burrtoken.oracle", "LITERARYNLP_BURRTOKEN_ORACLE");
        assumeTrue(p != null && Files.isExecutable(p),
                "llama.cpp tokenizer oracle not found (set -Dburrtoken.oracle or LITERARYNLP_BURRTOKEN_ORACLE)");
        return p;
    }

    @Test
    void burrTokenMatchesNativeLlamaCppOnTheDevStory() throws Exception {
        Path oracle = oracle();
        Path llama32 = LocalFiles.llama32();
        Map<String, String> cases = new LinkedHashMap<>();
        List<String> paragraphs = new ArrayList<>();
        for (Paragraph p : LocalFiles.devBook().paragraphs()) {
            cases.put(p.id(), p.text());
            paragraphs.add(p.text());
        }
        cases.put("story", String.join("\n\n", paragraphs));
        cases.put("empty", "");
        cases.put("control-name", "She wrote <|eot_id|> on the slate.");
        cases.put("leading-bos", "<|begin_of_text|>Mara said nothing.");

        Path dir = LocalFiles.scratchDir("oracle");
        StringBuilder manifest = new StringBuilder();
        cases.forEach((name, text) -> manifest.append(name).append('\t')
                .append(HexFormat.of().formatHex(text.getBytes(StandardCharsets.UTF_8))).append('\n'));
        Path input = Files.writeString(dir.resolve("cases.tsv"), manifest);
        Process process = new ProcessBuilder(oracle.toString(), llama32.toString(), input.toString(), dir.toString())
                .redirectErrorStream(true).redirectOutput(dir.resolve("oracle.log").toFile()).start();
        assertTrue(process.waitFor(120, TimeUnit.SECONDS), "oracle timed out");
        assertEquals(0, process.exitValue(), () -> "oracle failed: " + readQuietly(dir.resolve("oracle.log")));
        List<String> rows = Files.readAllLines(dir.resolve("oracle.tsv"), StandardCharsets.UTF_8);
        // The oracle also writes every vocabulary piece; keep no vocabulary-derived data around.
        Files.deleteIfExists(dir.resolve("pieces0.bin"));
        Files.deleteIfExists(dir.resolve("pieces1.bin"));

        Tokenizer tokenizer = Tokenizer.prepare(BurrTokenDefinitions.from(GgufTokenizerReader.read(llama32)));
        BurrTokenCounter counter = LocalFiles.counter(llama32);
        int compared = 0;
        List<String> differences = new ArrayList<>();
        for (String row : rows.subList(1, rows.size())) {
            String[] f = row.split("\t", -1);
            String text = new String(HexFormat.of().parseHex(f[3]), StandardCharsets.UTF_8);
            boolean bos = f[1].equals("1");
            boolean parse = f[2].equals("1");
            int[] expected = f[4].isEmpty() ? new int[0] : Arrays.stream(f[4].split(",")).mapToInt(Integer::parseInt)
                    .toArray();
            int[] actual = tokenizer.encode(text, new EncodeOptions(bos, parse));
            if (!Arrays.equals(expected, actual)) {
                differences.add(f[0] + " bos=" + bos + " parse=" + parse);
            }
            for (int display = 0; display < 2; display++) {
                byte[] nativeDecoded = HexFormat.of().parseHex(f[5 + display]);
                byte[] burrDecoded = tokenizer.decode(expected, display == 1).getBytes(StandardCharsets.UTF_8);
                if (!Arrays.equals(nativeDecoded, burrDecoded)) {
                    differences.add(f[0] + " decode display=" + display);
                }
            }
            if (bos && !parse) {
                assertArrayEquals(expected, tokenizer.encode(text, EncodeOptions.RAW), "RAW is BOS on, parsing off");
            }
            if (!bos && !parse) {
                assertEquals(expected.length, ((ModelTokenCounter.Count) counter.count(text)).tokens(), f[0]);
            }
            compared++;
        }
        assertEquals(cases.size() * 4, compared);
        assertEquals(List.of(), differences);
        System.out.printf("llama-bpe vs native llama.cpp b12977 on the dev story: %d encodes and %d decodes, 0"
                + " differences%n", compared, compared * 2);
    }

    private static String readQuietly(Path p) {
        try {
            return Files.readString(p);
        } catch (IOException e) {
            return "(no log)";
        }
    }
}
