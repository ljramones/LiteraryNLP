package org.dynamisengine.literarynlp.burrtoken;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import org.dynamisengine.literarynlp.source.Book;
import org.dynamisengine.literarynlp.source.Citation;
import org.dynamisengine.literarynlp.source.Citations;
import org.dynamisengine.literarynlp.source.Paragraph;
import org.dynamisengine.literarynlp.source.TextUnits;
import org.dynamisengine.literarynlp.text.SegmentedParagraph;
import org.dynamisengine.literarynlp.text.Segmenter;
import org.dynamisengine.literarynlp.text.Token;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Model-subword locations derived from BurrToken's token bytes, mapped to UTF-16, and kept distinct from document
 * offsets (citations) and LiteraryNLP's linguistic tokens.
 */
class SubwordOffsetsTest {

    private static BurrTokenCounter counter(String family) {
        return LocalFiles.counter(family.equals("llama-bpe") ? LocalFiles.llama32() : LocalFiles.vocab(family));
    }

    @ParameterizedTest
    @ValueSource(strings = {"gpt-2", "qwen2", "llama-bpe"})
    void subwordsTileEveryParagraphExactly(String family) throws IOException {
        BurrTokenCounter counter = counter(family);
        Book book = LocalFiles.devBook();
        int splitTokens = 0;
        for (Paragraph p : book.paragraphs()) {
            String text = p.text();
            ModelSubwords subwords = counter.subwords(text);
            assertEquals(((ModelTokenCounter.Count) counter.count(text)).tokens(), subwords.count());
            byte[] utf8 = text.getBytes(StandardCharsets.UTF_8);
            int at = 0;
            int at16 = 0;
            for (ModelSubword s : subwords.subwords()) {
                assertEquals(at, s.startUtf8(), "byte spans are contiguous");
                assertTrue(s.start() >= at16 - 2 && s.start() <= s.end());
                if (!s.splitsCodePoint()) {
                    String slice = text.substring(s.start(), s.end());
                    assertEquals(new String(utf8, s.startUtf8(), s.utf8Length(), StandardCharsets.UTF_8), slice);
                    assertEquals(TextUnits.utf8Index(text, s.start()), s.startUtf8());
                    assertEquals(TextUnits.utf8Index(text, s.end()), s.endUtf8());
                } else {
                    splitTokens++;
                    assertFalse(s.citable());
                }
                assertEquals(!s.splitsCodePoint() && TextUnits.isBoundary(text, s.start())
                        && TextUnits.isBoundary(text, s.end()), s.citable());
                at = s.endUtf8();
                at16 = s.end();
            }
            assertEquals(utf8.length, at);
        }
        // The story's lantern emoji 🏮 is several byte tokens for GPT-2, one token for Qwen2.
        if (family.equals("gpt-2")) {
            assertTrue(splitTokens > 0, "expected byte-split characters in GPT-2's tokens");
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"gpt-2", "qwen2"})
    void anEmojiSplitAcrossByteTokensMapsToTheWholeCharacter(String family) {
        BurrTokenCounter counter = counter(family);
        // Alone, 🏮 (F0 9F 8F AE) is three byte-level tokens for GPT-2 and a single token for Qwen2.
        ModelSubwords alone = counter.subwords("🏮");
        if (family.equals("gpt-2")) {
            assertEquals(3, alone.count());
            for (ModelSubword s : alone.subwords()) {
                assertTrue(s.splitsCodePoint() && !s.citable());
                assertEquals(0, s.start());
                assertEquals(2, s.end());
            }
            assertEquals(List.of(0, 2, 3), alone.subwords().stream().map(ModelSubword::startUtf8).toList());
        } else {
            assertEquals(1, alone.count());
            ModelSubword s = alone.subwords().getFirst();
            assertFalse(s.splitsCodePoint());
            assertTrue(s.citable());
            assertEquals(0, s.start());
            assertEquals(2, s.end());
        }

        // After a space, both families merge the space with the emoji's first bytes and split the rest.
        String text = "a lantern 🏮 here";
        int emoji = text.indexOf("🏮");
        List<ModelSubword> covering = counter.subwords(text).overlapping(emoji, emoji + 2);
        assertEquals(text.substring(emoji - 1, emoji + 2).getBytes(StandardCharsets.UTF_8).length,
                covering.stream().mapToInt(ModelSubword::utf8Length).sum());
        for (ModelSubword s : covering) {
            if (s.splitsCodePoint()) {
                assertFalse(s.citable());
                assertTrue(s.start() <= emoji && s.end() == emoji + 2, "widened to the whole emoji");
            }
        }
        assertEquals(emoji - 1, covering.getFirst().start());
        assertEquals(emoji + 2, covering.getLast().end());
        System.out.printf("%s: \" 🏮\" -> %s%n", family, covering.stream()
                .map(s -> s.tokenId() + "@bytes[" + s.startUtf8() + "," + s.endUtf8() + ")utf16[" + s.start() + ","
                        + s.end() + ")" + (s.splitsCodePoint() ? "split" : "")).toList());
    }

    @ParameterizedTest
    @ValueSource(strings = {"gpt-2", "qwen2", "llama-bpe"})
    void subwordsOfACitationMapToParagraphOffsets(String family) throws IOException {
        BurrTokenCounter counter = counter(family);
        Book book = LocalFiles.devBook();
        Paragraph p = book.paragraph("ch1.p1").orElseThrow();
        int start = p.text().indexOf("The sign");
        int end = p.text().indexOf("travellers");
        Citation citation = Citations.of(book, "ch1.p1", start, end);
        ModelSubwords local = counter.subwords(citation.text());
        int citable = 0;
        for (ModelSubword s : local.subwords()) {
            ModelSubword inParagraph = s.shifted(citation.start(), citation.startUtf8());
            assertEquals(s.citable(), !inParagraph.splitsCodePoint()
                    && TextUnits.isBoundary(p.text(), inParagraph.start())
                    && TextUnits.isBoundary(p.text(), inParagraph.end()));
            if (inParagraph.citable()) {
                citable++;
                // A citable subword is an exact document span: the core library accepts it and agrees on bytes.
                Citation sub = Citations.of(book, "ch1.p1", inParagraph.start(), inParagraph.end());
                assertEquals(inParagraph.startUtf8(), sub.startUtf8());
                assertEquals(inParagraph.endUtf8(), sub.endUtf8());
                assertEquals(citation.text().substring(s.start(), s.end()), sub.text());
            }
        }
        assertTrue(citable > 0);
        // The cited span holds 月見屋 and 🏮: document offsets (UTF-16, code points, bytes) all disagree here.
        assertTrue(citation.end() - citation.start() > citation.endCodePoint() - citation.startCodePoint());
        assertTrue(citation.endUtf8() - citation.startUtf8() > citation.end() - citation.start());
    }

    @ParameterizedTest
    @ValueSource(strings = {"gpt-2", "qwen2", "llama-bpe"})
    void linguisticTokensAndModelSubwordsAreDifferentThingsOverTheSameText(String family) throws IOException {
        BurrTokenCounter counter = counter(family);
        Book book = LocalFiles.devBook();
        int linguistic = 0;
        int model = 0;
        int straddling = 0;
        for (Paragraph p : book.paragraphs()) {
            SegmentedParagraph seg = Segmenter.segmentText(p.text());
            ModelSubwords subwords = counter.subwords(p.text());
            linguistic += seg.tokens().size();
            model += subwords.count();
            for (Token t : seg.tokens()) {
                List<ModelSubword> over = subwords.overlapping(t.start(), t.end());
                assertFalse(over.isEmpty(), "every linguistic token is covered by model tokens");
                assertTrue(over.getFirst().start() <= t.start() && over.getLast().end() >= t.end());
                if (over.getFirst().start() < t.start() || over.getLast().end() > t.end()) {
                    straddling++;
                }
            }
        }
        // Model tokens usually carry the preceding space, so most straddle a linguistic token's edges.
        assertTrue(straddling > 0);
        assertTrue(linguistic > 0 && model > 0);
        System.out.printf("%s: dev story %d linguistic tokens, %d model tokens, %d linguistic tokens straddled%n",
                family, linguistic, model, straddling);
    }

    @ParameterizedTest
    @ValueSource(strings = {"gpt-2", "qwen2", "llama-bpe"})
    void combiningMarksAreNeverReportedCitableInTheirMiddle(String family) {
        BurrTokenCounter counter = counter(family);
        String text = "Zoe\u0308 and Noe\u0308l";
        ModelSubwords subwords = counter.subwords(text);
        for (ModelSubword s : subwords.subwords()) {
            if (s.end() < text.length() && TextUnits.attachesToPrevious(text.codePointAt(s.end()))) {
                assertFalse(s.citable(), "subword ending before a combining mark");
            }
        }
        assertEquals(Arrays.stream(subwords.ids()).boxed().toList(),
                subwords.subwords().stream().map(ModelSubword::tokenId).toList());
    }
}
