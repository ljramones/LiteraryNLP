package org.dynamisengine.literarynlp.burrtoken;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.source.Book;
import org.dynamisengine.literarynlp.source.Chapter;
import org.dynamisengine.literarynlp.source.Citations;
import org.dynamisengine.literarynlp.source.Evidence;
import org.dynamisengine.literarynlp.source.Paragraph;
import org.junit.jupiter.api.Test;

/** Token-budgeted evidence packets with real BurrToken counts, and the unavailable path. */
class EvidencePacketsTest {

    /** Six ranked evidence items from the dev story: whole paragraphs of chapter 1, in reading order. */
    private static List<Evidence> ranked() throws IOException {
        Book book = LocalFiles.devBook();
        List<Evidence> out = new ArrayList<>();
        for (Paragraph p : book.chapters().getFirst().paragraphs().subList(0, 6)) {
            out.add(Evidence.supports("test", "paragraph " + p.id(),
                    Citations.of(book, p.id(), 0, p.text().length())));
        }
        return out;
    }

    private static int count(ModelTokenCounter counter, String text) {
        return assertInstanceOf(ModelTokenCounter.Count.class, counter.count(text)).tokens();
    }

    @Test
    void everythingFitsUnderALargeBudget() throws IOException {
        BurrTokenCounter counter = LocalFiles.counter(LocalFiles.llama32());
        List<Evidence> evidence = ranked();
        EvidencePacket packet = EvidencePackets.build(evidence, counter, 100_000);
        assertTrue(packet.budgetAvailable());
        assertEquals(counter.tokenizerId(), packet.tokenizerId());
        assertEquals(evidence.size(), packet.included().size());
        assertTrue(packet.dropped().isEmpty());
        int total = packet.totalTokens().orElseThrow();
        assertEquals(count(counter, packet.text()), total, "total is the exact count of the packet text");
        assertEquals(total, packet.items().stream().mapToInt(i -> i.addedTokens().orElseThrow()).sum());
        for (EvidencePacket.Item item : packet.items()) {
            assertEquals(count(counter, item.rendered()), item.tokens().orElseThrow());
            assertTrue(item.rendered().endsWith(item.evidence().citation().text()));
            assertTrue(item.rendered().startsWith("[" + item.evidence().citation().locator() + "] "));
        }
        assertEquals(String.join(EvidencePackets.SEPARATOR,
                packet.items().stream().map(EvidencePacket.Item::rendered).toList()), packet.text());
    }

    @Test
    void dropsWholeItemsAndKeepsARankPrefix() throws IOException {
        BurrTokenCounter counter = LocalFiles.counter(LocalFiles.vocab("gpt-2"));
        List<Evidence> evidence = ranked();
        String firstTwo = EvidencePackets.DEFAULT_RENDERER.apply(evidence.get(0)) + EvidencePackets.SEPARATOR
                + EvidencePackets.DEFAULT_RENDERER.apply(evidence.get(1));
        int budget = count(counter, firstTwo);

        EvidencePacket packet = EvidencePackets.build(evidence, counter, budget);
        assertEquals(List.of(EvidencePacket.Status.INCLUDED, EvidencePacket.Status.INCLUDED,
                EvidencePacket.Status.OVER_BUDGET, EvidencePacket.Status.AFTER_CUTOFF,
                EvidencePacket.Status.AFTER_CUTOFF, EvidencePacket.Status.AFTER_CUTOFF),
                packet.items().stream().map(EvidencePacket.Item::status).toList());
        assertEquals(firstTwo, packet.text());
        assertEquals(budget, packet.totalTokens().orElseThrow());
        for (EvidencePacket.Item dropped : packet.dropped()) {
            assertFalse(packet.text().contains(dropped.evidence().citation().text()), "no part of a dropped item");
            assertTrue(dropped.tokens().isPresent(), "dropped items are still counted");
        }
        EvidencePacket.Item over = packet.items().get(2);
        assertTrue(budget + over.addedTokens().orElseThrow() > budget);
        assertTrue(over.note().contains("over the budget of " + budget), over::note);

        // One token less and the second item no longer fits: still whole items only.
        EvidencePacket tighter = EvidencePackets.build(evidence, counter, budget - 1);
        assertEquals(1, tighter.included().size());
        assertEquals(EvidencePackets.DEFAULT_RENDERER.apply(evidence.getFirst()), tighter.text());
        assertTrue(tighter.totalTokens().orElseThrow() <= budget - 1);
    }

    @Test
    void aZeroBudgetIncludesNothingAndAHugeFirstItemDoesNotBlockByBeingCut() throws IOException {
        BurrTokenCounter counter = LocalFiles.counter(LocalFiles.vocab("qwen2"));
        EvidencePacket packet = EvidencePackets.build(ranked(), counter, 0);
        assertTrue(packet.included().isEmpty());
        assertEquals("", packet.text());
        assertEquals(0, packet.totalTokens().orElseThrow());
        assertEquals(EvidencePacket.Status.OVER_BUDGET, packet.items().getFirst().status());
        assertTrue(EvidencePackets.build(List.of(), counter, 10).items().isEmpty());
        assertThrows(IllegalArgumentException.class, () -> EvidencePackets.build(List.of(), counter, -1));
    }

    @Test
    void anUnavailableCounterMeansNoBudgetingAndNoEstimate() throws IOException {
        List<Evidence> evidence = ranked();
        ModelTokenCounter wordPiece = BurrTokenCounter.openOrUnavailable(LocalFiles.vocab("bert-bge"));
        assertEquals(Optional.empty(), wordPiece.tokenizerId());
        EvidencePacket packet = EvidencePackets.build(evidence, wordPiece, 4096);
        assertFalse(packet.budgetAvailable());
        EvidencePacket.Unbudgeted why = assertInstanceOf(EvidencePacket.Unbudgeted.class, packet.budget());
        assertTrue(why.reason().startsWith("token budgeting unavailable: "));
        assertTrue(why.reason().contains("WordPiece"), why::reason);
        assertTrue(packet.included().isEmpty());
        assertEquals("", packet.text());
        assertTrue(packet.totalTokens().isEmpty());
        assertTrue(packet.items().stream().allMatch(i -> i.status() == EvidencePacket.Status.NOT_BUDGETED
                && i.tokens().isEmpty() && i.addedTokens().isEmpty()));
        assertEquals(evidence.size(), packet.items().size());
    }

    @Test
    void anExplicitlyUnavailableCounterAlsoMeansNoBudgeting() throws IOException {
        List<Evidence> evidence = ranked();
        EvidencePacket none = EvidencePackets.build(evidence, ModelTokenCounter.unavailable("no model chosen"), 10);
        assertEquals("token budgeting unavailable: no model chosen",
                ((EvidencePacket.Unbudgeted) none.budget()).reason());
        assertEquals("", none.text());
        assertEquals(evidence.size(), none.dropped().size());
        Map<String, Object> json = Json.parseObject(Json.write(none.toJson()));
        assertEquals(Boolean.FALSE, Json.asObject(json.get("budget")).get("available"));
    }

    @Test
    void anUncountableItemIsLeftOutAndTheNextIsTried() throws IOException {
        Book book = new Book("doc", "T", List.of(new Chapter("c1", "", List.of(
                new Paragraph("p1", "A clean line."),
                new Paragraph("p2", "A broken \uD800 line."),
                new Paragraph("p3", "Another clean line.")))));
        List<Evidence> evidence = List.of(
                Evidence.supports("t", "", Citations.of(book, "p1", 0, 13)),
                Evidence.supports("t", "", Citations.of(book, "p2", 0, 16)),
                Evidence.supports("t", "", Citations.of(book, "p3", 0, 19)));
        BurrTokenCounter counter = LocalFiles.counter(LocalFiles.vocab("gpt-2"));
        EvidencePacket packet = EvidencePackets.build(evidence, counter, 1000);
        assertEquals(List.of(EvidencePacket.Status.INCLUDED, EvidencePacket.Status.UNCOUNTABLE,
                EvidencePacket.Status.INCLUDED), packet.items().stream().map(EvidencePacket.Item::status).toList());
        assertTrue(packet.items().get(1).note().contains("MALFORMED_INPUT"));
        assertEquals(count(counter, packet.text()), packet.totalTokens().orElseThrow());
    }

    @Test
    void sumsOfItemCountsAreNotUsedBecauseTheyCanBeWrong() throws IOException {
        // Whether separators merge with their neighbours depends on the family; the packet total never assumes.
        for (BurrTokenCounter counter : List.of(LocalFiles.counter(LocalFiles.vocab("gpt-2")),
                LocalFiles.counter(LocalFiles.vocab("qwen2")), LocalFiles.counter(LocalFiles.llama32()))) {
            EvidencePacket packet = EvidencePackets.build(ranked(), counter, 100_000);
            int ownSum = packet.items().stream().mapToInt(i -> i.tokens().orElseThrow()).sum();
            int total = packet.totalTokens().orElseThrow();
            assertEquals(count(counter, packet.text()), total);
            System.out.printf("%s: packet %d tokens exact, item counts sum to %d (+%d separators)%n",
                    counter.family().label(), total, ownSum, packet.items().size() - 1);
        }
    }

    @Test
    void packetsWriteJson() throws IOException {
        EvidencePacket packet = EvidencePackets.build(ranked(), LocalFiles.counter(LocalFiles.vocab("gpt-2")), 80);
        Map<String, Object> json = Json.parseObject(Json.write(packet.toJson()));
        Map<String, Object> budget = Json.asObject(json.get("budget"));
        assertEquals(Boolean.TRUE, budget.get("available"));
        assertEquals(packet.tokenizerId().orElseThrow(), budget.get("tokenizerId"));
        assertEquals((long) packet.totalTokens().orElseThrow(), budget.get("totalTokens"));
        List<Map<String, Object>> items = Json.objects(json, "items");
        assertEquals(6, items.size());
        assertEquals("INCLUDED", items.getFirst().get("status"));
        assertEquals(packet.text(), json.get("text"));
    }
}
