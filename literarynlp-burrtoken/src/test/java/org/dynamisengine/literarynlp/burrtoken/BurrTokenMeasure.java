package org.dynamisengine.literarynlp.burrtoken;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.dynamisengine.burrtoken.Tokenizer;
import org.dynamisengine.burrtoken.TokenizerDefinition;
import org.dynamisengine.literarynlp.source.Book;
import org.dynamisengine.literarynlp.source.BookJson;
import org.dynamisengine.literarynlp.source.Paragraph;

/**
 * Timing harness, not a test: run one family per fresh JVM so that "cold" really is the first use in the process.
 *
 * <pre>
 * java -cp CLASSPATH [--add-modules jdk.incubator.vector] \
 *     org.dynamisengine.literarynlp.burrtoken.BurrTokenMeasure GGUF_PATH DEV_BOOK_JSON
 * </pre>
 *
 * <p>Prints one tab-separated line: family, encoder path, GGUF metadata read, definition build, cold prepare, cold
 * first encode of the dev story, warm prepare (median of 7), warm encode (median, min and max of 25 batches of 200
 * encodes after warm-up), throughput and the story's size in bytes and tokens. Times are wall-clock
 * {@link System#nanoTime()} on one thread; nothing here is a benchmark claim beyond this machine and run.
 */
public final class BurrTokenMeasure {
    private BurrTokenMeasure() {
    }

    /**
     * Runs the measurement.
     *
     * @param args the GGUF path and the dev story's book JSON path
     * @throws Exception on any failure
     */
    public static void main(String[] args) throws Exception {
        Path gguf = Path.of(args[0]);
        Book book = BookJson.read(Path.of(args[1]));
        List<String> paragraphs = new ArrayList<>();
        for (Paragraph p : book.paragraphs()) {
            paragraphs.add(p.text());
        }
        String story = String.join("\n\n", paragraphs);
        int storyBytes = story.getBytes(StandardCharsets.UTF_8).length;

        long t0 = System.nanoTime();
        GgufTokenizerData data = GgufTokenizerReader.read(gguf);
        long t1 = System.nanoTime();
        TokenizerDefinition definition = BurrTokenDefinitions.from(data);
        long t2 = System.nanoTime();
        Tokenizer tokenizer = Tokenizer.prepare(definition);
        long t3 = System.nanoTime();
        int[] first = tokenizer.encode(story, BurrTokenCounter.COUNT_OPTIONS);
        long t4 = System.nanoTime();

        long[] prepares = new long[7];
        for (int i = 0; i < prepares.length; i++) {
            long s = System.nanoTime();
            Tokenizer.prepare(definition);
            prepares[i] = System.nanoTime() - s;
        }
        Arrays.sort(prepares);

        int sink = 0;
        long warmUntil = System.nanoTime() + 3_000_000_000L;
        while (System.nanoTime() < warmUntil) {
            sink += tokenizer.encode(story, BurrTokenCounter.COUNT_OPTIONS).length;
        }
        int batches = 25;
        int perBatch = 200;
        long[] perEncode = new long[batches];
        for (int b = 0; b < batches; b++) {
            long s = System.nanoTime();
            for (int i = 0; i < perBatch; i++) {
                sink += tokenizer.encode(story, BurrTokenCounter.COUNT_OPTIONS).length;
            }
            perEncode[b] = (System.nanoTime() - s) / perBatch;
        }
        Arrays.sort(perEncode);
        long median = perEncode[batches / 2];
        double mbPerSecond = storyBytes / (median / 1e9) / 1e6;
        double tokensPerSecond = first.length / (median / 1e9);
        System.out.printf("%s\t%s\tread_ms=%.1f\tdefinition_ms=%.1f\tprepare_cold_ms=%.1f\tencode_cold_ms=%.2f"
                        + "\tprepare_warm_ms=%.1f\tencode_warm_us=%.1f\tencode_warm_min_us=%.1f\tencode_warm_max_us=%.1f"
                        + "\tMB_per_s=%.1f\ttokens_per_s=%.0f\tstory_bytes=%d\tstory_tokens=%d\tsink=%d%n",
                data.family(), tokenizer.encoderPath(), (t1 - t0) / 1e6, (t2 - t1) / 1e6, (t3 - t2) / 1e6,
                (t4 - t3) / 1e6, prepares[prepares.length / 2] / 1e6, median / 1e3, perEncode[0] / 1e3,
                perEncode[batches - 1] / 1e3, mbPerSecond, tokensPerSecond, storyBytes, first.length, sink % 10);
    }
}
