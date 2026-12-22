package org.dynamisengine.literarynlp.onnx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.source.Book;
import org.dynamisengine.literarynlp.source.Chapter;
import org.dynamisengine.literarynlp.source.Citation;
import org.dynamisengine.literarynlp.source.CitationCheck;
import org.dynamisengine.literarynlp.source.Citations;
import org.dynamisengine.literarynlp.source.Paragraph;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.io.TempDir;

/** Exact id and offset parity with Hugging Face tokenizers, from the committed reference. */
class WordPieceParityTest {
    private static final Map<String, Object> REFERENCE = Fixtures.reference();
    private static final List<ReferenceInput> INPUTS = ReferenceInput.all(REFERENCE);

    @TestFactory
    Stream<DynamicTest> idsAndOffsetsMatchTheReference() {
        WordPieceTokenizer tokenizer = TestModel.tokenizer();
        return INPUTS.stream().map(input -> DynamicTest.dynamicTest(input.id(), () -> {
            List<String> problems = compare(tokenizer.encode(input.text()), input);
            if (!problems.isEmpty()) {
                fail(input.id() + ": " + String.join("; ", problems));
            }
        }));
    }

    @Test
    void parityCountsAreReported() {
        WordPieceTokenizer tokenizer = TestModel.tokenizer();
        int idMatches = 0;
        int offsetMatches = 0;
        int subwords = 0;
        int hard = 0;
        for (ReferenceInput input : INPUTS) {
            Encoding e = tokenizer.encode(input.text());
            subwords += input.ids().size();
            hard += input.id().startsWith("hard:") ? 1 : 0;
            if (idsOf(e).equals(input.ids())) {
                idMatches++;
            }
            if (spansAndWordsMatch(e, input)) {
                offsetMatches++;
            }
        }
        Map<String, Object> report = Json.obj();
        report.put("inputs", INPUTS.size());
        report.put("devParagraphs", INPUTS.size() - hard);
        report.put("hardCases", hard);
        report.put("referenceSubwords", subwords);
        report.put("idParity", idMatches);
        report.put("offsetParity", offsetMatches);
        Fixtures.writeReport("tokenizer-parity.json", report);
        System.out.printf("tokenizer parity: ids %d/%d, offsets+words %d/%d inputs (%d subwords)%n",
                idMatches, INPUTS.size(), offsetMatches, INPUTS.size(), subwords);
        assertEquals(INPUTS.size(), idMatches);
        assertEquals(INPUTS.size(), offsetMatches);
    }

    @Test
    void everySingleCodePointMatchesTheReference() throws NoSuchAlgorithmException {
        WordPieceTokenizer tokenizer = TestModel.tokenizer();
        Map<String, Object> exhaustive = Json.object(Json.object(REFERENCE, "tokenizer"), "exhaustive");
        int bits = Json.integer(exhaustive, "blockBits");
        Map<Integer, String> expected = new LinkedHashMap<>();
        for (Map<String, Object> block : Json.objects(exhaustive, "blocks")) {
            expected.put(Json.integer(block, "block"), Json.str(block, "sha256"));
        }
        long started = System.nanoTime();
        Map<Integer, MessageDigest> digests = new LinkedHashMap<>();
        int count = 0;
        for (int cp = 0; cp <= Character.MAX_CODE_POINT; cp++) {
            if (cp >= Character.MIN_SURROGATE && cp <= Character.MAX_SURROGATE) {
                continue;
            }
            String text = "a" + Character.toString(cp) + "b";
            String line = exhaustiveLine(cp, tokenizer.encode(text));
            MessageDigest digest = digests.get(cp >> bits);
            if (digest == null) {
                digest = MessageDigest.getInstance("SHA-256");
                digests.put(cp >> bits, digest);
            }
            digest.update(line.getBytes(StandardCharsets.UTF_8));
            count++;
        }
        List<String> mismatched = new ArrayList<>();
        for (Map.Entry<Integer, String> e : expected.entrySet()) {
            String actual = HexFormat.of().formatHex(digests.get(e.getKey()).digest());
            if (!actual.equals(e.getValue())) {
                mismatched.add(Integer.toHexString(e.getKey() << bits));
            }
        }
        double seconds = (System.nanoTime() - started) / 1e9;
        System.out.printf("exhaustive parity: %d code points in %d blocks, %d mismatched blocks %s (%.1f s)%n",
                count, expected.size(), mismatched.size(), mismatched, seconds);
        assertEquals(Json.integer(exhaustive, "codePoints"), count);
        assertEquals(expected.size(), digests.size());
        assertTrue(mismatched.isEmpty(), "blocks differing from the reference: " + mismatched);
    }

    @Test
    void vocabTxtGivesTheSameEncodings() throws IOException {
        WordPieceTokenizer fromJson = TestModel.tokenizer();
        WordPieceTokenizer fromVocab = WordPieceTokenizer.fromVocabTxt(TestModel.require().resolve("vocab.txt"), 128);
        assertEquals(fromJson.vocabularySize(), fromVocab.vocabularySize());
        for (int id = 0; id < fromJson.vocabularySize(); id++) {
            assertEquals(fromJson.piece(id), fromVocab.piece(id), "id " + id);
        }
        for (ReferenceInput input : INPUTS) {
            assertEquals(fromJson.encode(input.text()), fromVocab.encode(input.text()), input.id());
        }
    }

    @Test
    void modelFilesAreTheOnesTheReferenceWasMadeFrom() throws IOException, NoSuchAlgorithmException {
        Path dir = TestModel.require();
        Map<String, Object> files = Json.object(Json.object(REFERENCE, "model"), "files");
        for (String name : List.of("tokenizer.json", "vocab.txt", "model.onnx", "config.json")) {
            Map<String, Object> expected = Json.object(files, name);
            assertEquals(Json.str(expected, "sha256"), sha256(dir.resolve(name)), name);
            assertEquals((long) (Long) expected.get("bytes"), Files.size(dir.resolve(name)), name);
        }
    }

    @Test
    void whitespaceClassIsWhiteSpaceMinusControls() {
        CharClasses classes = CharClasses.get();
        for (int cp = 0; cp <= Character.MAX_CODE_POINT; cp++) {
            boolean listed = classes.of(cp) == CharClasses.WHITESPACE;
            boolean derived = CharClasses.isWhitespace(cp) && classes.of(cp) != CharClasses.CONTROL;
            assertEquals(derived, listed, "U+" + Integer.toHexString(cp));
        }
    }

    @Test
    void truncatesTo128WithSpecialTokens() {
        WordPieceTokenizer tokenizer = TestModel.tokenizer();
        assertEquals(128, tokenizer.maxLength());
        ReferenceInput longest = input("hard:long-128");
        Encoding e = tokenizer.encode(longest.text());
        assertEquals(128, e.size());
        assertTrue(e.truncated());
        assertEquals(longest.untruncatedLength(), e.untruncatedLength());
        assertEquals("[CLS]", e.subwords().getFirst().piece());
        assertEquals("[SEP]", e.subwords().getLast().piece());
        assertFalse(tokenizer.encode(input("hard:long-boundary").text()).truncated());
        assertEquals(128, tokenizer.encode(input("hard:long-boundary").text()).size());
        Encoding plus = tokenizer.encode(input("hard:long-boundary-plus").text());
        assertTrue(plus.truncated());
        assertEquals(129, plus.untruncatedLength());

        WordPieceTokenizer short16 = tokenizer.withMaxLength(16);
        Encoding cut = short16.encode(longest.text());
        assertEquals(16, cut.size());
        assertEquals(e.subwords().subList(0, 15), cut.subwords().subList(0, 15));
        assertEquals("[SEP]", cut.subwords().getLast().piece());
        assertThrows(IllegalArgumentException.class, () -> tokenizer.withMaxLength(1));
    }

    @Test
    void subwordSpansBecomeValidCitations() {
        WordPieceTokenizer tokenizer = TestModel.tokenizer();
        Book book = Fixtures.devBook();
        int cited = 0;
        List<String> widened = new ArrayList<>();
        for (Paragraph p : book.paragraphs()) {
            Encoding e = tokenizer.encode(p.text());
            for (int i = 0; i < e.size(); i++) {
                Subword s = e.subwords().get(i);
                if (!s.hasSpan()) {
                    continue;
                }
                Citation c = e.citeSubword(book, p.id(), 0, i);
                assertEquals(CitationCheck.Status.VALID, Citations.verify(book, c).status(), c.locator());
                assertTrue(c.start() <= s.start() && c.end() >= s.end());
                if (c.start() != s.start() || c.end() != s.end()) {
                    widened.add(s.piece() + " " + p.id() + "[" + s.start() + "," + s.end() + ") -> " + c.locator());
                }
                cited++;
            }
        }
        System.out.printf("subword citations: %d verified, %d widened to a boundary %s%n", cited, widened.size(), widened);
        assertTrue(cited > 500);

        String nfd = "Zoe\u0308 Brandt";
        Book small = new Book("nfd", "", List.of(new Chapter("c", "", List.of(new Paragraph("p", nfd)))));
        Encoding e = tokenizer.encode(nfd);
        assertEquals("zoe", e.subwords().get(1).piece());
        assertEquals(3, e.subwords().get(1).end(), "the reference span stops before the stripped mark");
        Citation c = e.citeSubword(small, "p", 0, 1);
        assertEquals("Zoe\u0308", c.text());
        assertThrows(IllegalArgumentException.class, () -> e.citeSubword(small, "p", 0, 0));
        assertThrows(IllegalArgumentException.class, () -> e.citeSubword(small, "p", 1, 1));
    }

    @Test
    void unsupportedConfigurationsAreRejected(@TempDir Path dir) throws IOException {
        String original = Files.readString(TestModel.require().resolve("tokenizer.json"));
        Map<String, String> edits = Map.of(
                "normalizer", original.replaceFirst("\"BertNormalizer\"", "\"NFKC\""),
                "model", original.replaceFirst("(\"model\": ?\\{\\s*\"type\": ?)\"WordPiece\"", "$1\"BPE\""),
                "added", original.replaceFirst("\"normalized\": ?false", "\"normalized\": true"),
                "truncation", original.replaceFirst("\"direction\": ?\"Right\"", "\"direction\": \"Left\""));
        for (Map.Entry<String, String> edit : edits.entrySet()) {
            assertFalse(edit.getValue().equals(original), edit.getKey() + " edit did not apply");
            Path file = dir.resolve(edit.getKey() + ".json");
            Files.writeString(file, edit.getValue());
            assertThrows(IOException.class, () -> WordPieceTokenizer.fromTokenizerJson(file), edit.getKey());
        }
    }

    // ------------------------------------------------------------------ helpers

    private static ReferenceInput input(String id) {
        return INPUTS.stream().filter(i -> i.id().equals(id)).findFirst().orElseThrow();
    }

    static List<Integer> idsOf(Encoding e) {
        List<Integer> ids = new ArrayList<>();
        for (Subword s : e.subwords()) {
            ids.add(s.id());
        }
        return ids;
    }

    private static boolean spansAndWordsMatch(Encoding e, ReferenceInput input) {
        if (e.size() != input.spans().size()) {
            return false;
        }
        for (int i = 0; i < e.size(); i++) {
            Subword s = e.subwords().get(i);
            int[] span = input.spans().get(i);
            boolean same = span == null ? !s.hasSpan() : s.hasSpan() && s.start() == span[0] && s.end() == span[1];
            if (!same || s.word() != input.words().get(i) || s.special() != input.special().get(i)) {
                return false;
            }
        }
        return true;
    }

    private static List<String> compare(Encoding e, ReferenceInput input) {
        List<String> problems = new ArrayList<>();
        if (!idsOf(e).equals(input.ids())) {
            problems.add("ids " + idsOf(e) + " expected " + input.ids());
        }
        if (!e.pieces().equals(input.pieces())) {
            problems.add("pieces " + e.pieces() + " expected " + input.pieces());
        }
        if (!spansAndWordsMatch(e, input)) {
            List<String> actual = new ArrayList<>();
            for (Subword s : e.subwords()) {
                actual.add(s.piece() + "@" + s.start() + "-" + s.end() + "/w" + s.word());
            }
            List<String> expected = new ArrayList<>();
            for (int i = 0; i < input.pieces().size(); i++) {
                int[] span = input.spans().get(i);
                expected.add(input.pieces().get(i) + "@" + (span == null ? "-1--1" : span[0] + "-" + span[1])
                        + "/w" + input.words().get(i));
            }
            problems.add("spans " + actual + " expected " + expected);
        }
        List<Integer> mask = new ArrayList<>();
        List<Integer> types = new ArrayList<>();
        for (long v : e.attentionMask()) {
            mask.add((int) v);
        }
        for (long v : e.typeIds()) {
            types.add((int) v);
        }
        if (!mask.equals(input.attentionMask()) || !types.equals(input.typeIds())) {
            problems.add("attention mask or type ids differ");
        }
        if (e.untruncatedLength() != input.untruncatedLength()) {
            problems.add("untruncated length " + e.untruncatedLength() + " expected " + input.untruncatedLength());
        }
        return problems;
    }

    private static String exhaustiveLine(int cp, Encoding e) {
        StringBuilder ids = new StringBuilder();
        StringBuilder spans = new StringBuilder();
        StringBuilder words = new StringBuilder();
        for (Subword s : e.subwords()) {
            if (s.special()) {
                continue;
            }
            if (!ids.isEmpty()) {
                ids.append(',');
                spans.append(',');
                words.append(',');
            }
            ids.append(s.id());
            spans.append(s.start()).append('-').append(s.end());
            words.append(s.word());
        }
        return Integer.toHexString(cp) + "|" + ids + "|" + spans + "|" + words + "\n";
    }

    static String sha256(Path file) throws IOException, NoSuchAlgorithmException {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (InputStream in = Files.newInputStream(file)) {
            byte[] buffer = new byte[1 << 20];
            int n;
            while ((n = in.read(buffer)) > 0) {
                digest.update(buffer, 0, n);
            }
        }
        return HexFormat.of().formatHex(digest.digest());
    }
}
