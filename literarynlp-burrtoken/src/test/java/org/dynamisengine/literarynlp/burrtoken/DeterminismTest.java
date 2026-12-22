package org.dynamisengine.literarynlp.burrtoken;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.source.Book;
import org.dynamisengine.literarynlp.source.Citations;
import org.dynamisengine.literarynlp.source.Evidence;
import org.dynamisengine.literarynlp.source.Paragraph;
import org.junit.jupiter.api.Test;

/** The same inputs give the same identity, counts and packets: across fresh loads, repeated calls and threads. */
class DeterminismTest {
    /** BurrToken's Llama 3.1 identity, as its own 1.1.0 qualification log records it for Llama 3.1 and 3.2 files. */
    private static final String LLAMA31_IDENTITY =
            "burr.llama31-bpe.v1:18dce9a168352b6fb4fbcd86a0a0355b68b3488f16db6a889e3c70370594d3e3";

    @Test
    void freshLoadsAgreeOnIdentityAndCounts() throws IOException {
        Book book = LocalFiles.devBook();
        for (Path gguf : List.of(LocalFiles.vocab("gpt-2"), LocalFiles.vocab("qwen2"), LocalFiles.llama32())) {
            BurrTokenCounter a = BurrTokenCounter.open(gguf);
            BurrTokenCounter b = BurrTokenCounter.open(gguf);
            assertNotSame(a, b);
            assertEquals(a.tokenizerId(), b.tokenizerId());
            for (Paragraph p : book.paragraphs()) {
                ModelTokenCounter.Result first = a.count(p.text());
                assertEquals(first, b.count(p.text()));
                assertEquals(first, a.count(p.text()));
                assertEquals(a.subwords(p.text()), b.subwords(p.text()));
            }
        }
    }

    @Test
    void theLlamaIdentityIsStableAndCanBePinned() throws IOException {
        Path llama = LocalFiles.llama32();
        assertEquals(LLAMA31_IDENTITY, LocalFiles.counter(llama).tokenizerId().orElseThrow());
        assertEquals(LLAMA31_IDENTITY, BurrTokenCounter.open(llama, LLAMA31_IDENTITY).tokenizerId().orElseThrow());
        TokenizerRefusedException e = assertThrows(TokenizerRefusedException.class,
                () -> BurrTokenCounter.open(llama, LLAMA31_IDENTITY.replace("18dc", "18dd")));
        assertTrue(e.reason().contains("IDENTITY_MISMATCH"), e::reason);
    }

    @Test
    void packetsAreIdenticalAcrossRunsAndCounters() throws IOException {
        Book book = LocalFiles.devBook();
        List<Evidence> evidence = new ArrayList<>();
        for (Paragraph p : book.paragraphs()) {
            evidence.add(Evidence.supports("test", "", Citations.of(book, p.id(), 0, p.text().length())));
        }
        Path gguf = LocalFiles.vocab("gpt-2");
        EvidencePacket a = EvidencePackets.build(evidence, BurrTokenCounter.open(gguf), 300);
        EvidencePacket b = EvidencePackets.build(evidence, BurrTokenCounter.open(gguf), 300);
        assertEquals(a, b);
        assertEquals(Json.write(a.toJson()), Json.write(b.toJson()));
        assertTrue(a.included().size() > 1 && !a.dropped().isEmpty());
    }

    @Test
    void sharedCounterGivesTheSameCountsOnEveryThread() throws Exception {
        Book book = LocalFiles.devBook();
        BurrTokenCounter counter = LocalFiles.counter(LocalFiles.llama32());
        List<ModelTokenCounter.Result> expected = book.paragraphs().stream().map(p -> counter.count(p.text())).toList();
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            List<Future<List<ModelTokenCounter.Result>>> futures = new ArrayList<>();
            for (int t = 0; t < 16; t++) {
                futures.add(pool.submit(() -> book.paragraphs().stream().map(p -> counter.count(p.text())).toList()));
            }
            for (Future<List<ModelTokenCounter.Result>> f : futures) {
                assertEquals(expected, f.get());
            }
        } finally {
            pool.shutdownNow();
        }
    }
}
