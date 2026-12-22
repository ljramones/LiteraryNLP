package org.dynamisengine.literarynlp.onnx;

import java.io.IOException;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.source.Citation;

/**
 * Measures load time, first and warm latency, batch throughput and memory on the dev story.
 *
 * <p>Meaningful only as the first model load in a fresh JVM (the surefire configuration forks one
 * JVM per test class). Run standalone with {@code java -cp ... OnnxBenchmark [modelDir]} to measure
 * the process's peak resident set size from outside as well.
 */
final class OnnxBenchmark {
    private OnnxBenchmark() {
    }

    /** Runs the benchmark and returns the report. */
    static Map<String, Object> run(Path modelDirectory) throws IOException {
        long jvmUptimeAtStart = ManagementFactory.getRuntimeMXBean().getUptime();
        List<String> sentences = Fixtures.sentences(Fixtures.devBook()).stream().map(Citation::text).toList();
        Map<String, Object> report = Json.obj();
        report.put("hardware", hardware());
        report.put("jvmUptimeBeforeLoadMs", jvmUptimeAtStart);
        double rssBeforeLoad = peakRssBytes() / 1048576.0;
        double rssOneSession;

        long t0 = System.nanoTime();
        try (MiniLmEmbedder embedder = MiniLmEmbedder.open(modelDirectory)) {
            double openMs = ms(System.nanoTime() - t0);
            MiniLmEmbedder.LoadReport load = embedder.loadReport();
            Map<String, Object> loading = Json.obj();
            loading.put("totalMs", openMs);
            loading.put("tokenizerJsonMs", ms(load.tokenizer().toNanos()));
            loading.put("runtimeInitMs", ms(load.runtime().toNanos()));
            loading.put("sessionCreateMs", ms(load.session().toNanos()));
            report.put("coldLoad", loading);
            report.put("onnxRuntime", load.onnxRuntimeVersion());
            report.put("model", load.modelId());

            long f0 = System.nanoTime();
            embedder.embed(sentences.getFirst());
            report.put("firstInferenceMs", ms(System.nanoTime() - f0));

            for (int i = 0; i < 20; i++) {
                embedder.embed(sentences.get(i % sentences.size()));
            }
            List<Double> latencies = new ArrayList<>();
            for (int pass = 0; pass < 5; pass++) {
                for (String s : sentences) {
                    long s0 = System.nanoTime();
                    embedder.embed(s);
                    latencies.add(ms(System.nanoTime() - s0));
                }
            }
            report.put("warmSingleSentenceMs", summary(latencies));

            report.put("batchThroughput", throughput(embedder, sentences));
            rssOneSession = peakRssBytes() / 1048576.0;
            try (MiniLmEmbedder oneThread = MiniLmEmbedder.open(modelDirectory, new MiniLmEmbedder.Options(1, 32))) {
                report.put("batchThroughputOneThread", throughput(oneThread, sentences));
            }

            List<Encoding> warm = new ArrayList<>();
            long k0 = System.nanoTime();
            int rounds = 200;
            int subwords = 0;
            for (int r = 0; r < rounds; r++) {
                for (String s : sentences) {
                    Encoding e = embedder.tokenizer().encode(s);
                    subwords += e.size();
                    if (r == 0) {
                        warm.add(e);
                    }
                }
            }
            double tokSeconds = (System.nanoTime() - k0) / 1e9;
            Map<String, Object> tok = Json.obj();
            tok.put("sentencesPerSecond", rounds * sentences.size() / tokSeconds);
            tok.put("subwordsPerSecond", subwords / tokSeconds);
            tok.put("meanSubwordsPerSentence", warm.stream().mapToInt(Encoding::size).average().orElse(0));
            report.put("tokenizer", tok);
        }
        System.gc();
        Map<String, Object> memory = Json.obj();
        memory.put("heapUsedAfterGcMiB", ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed() / 1048576.0);
        memory.put("peakRssBeforeModelMiB", rssBeforeLoad);
        memory.put("peakRssOneSessionMiB", rssOneSession);
        memory.put("peakRssEndMiB", peakRssBytes() / 1048576.0);
        memory.put("note", "getrusage ru_maxrss of the whole JVM; 'one session' is after load, warm-up, single and"
                + " batch runs with one embedder open; 'end' also had a second (one-thread) session open");
        report.put("memory", memory);
        report.put("sentences", sentences.size());
        return report;
    }

    private static Map<String, Object> throughput(MiniLmEmbedder embedder, List<String> sentences) {
        for (int i = 0; i < 2; i++) {
            embedder.embedAll(sentences);
        }
        List<Double> rates = new ArrayList<>();
        for (int run = 0; run < 10; run++) {
            long b0 = System.nanoTime();
            embedder.embedAll(sentences);
            rates.add(sentences.size() / ((System.nanoTime() - b0) / 1e9));
        }
        Map<String, Object> m = Json.obj();
        m.put("batchSize", embedder.options().batchSize());
        m.put("intraOpThreads", embedder.options().intraOpThreads() == 0 ? "runtime default"
                : String.valueOf(embedder.options().intraOpThreads()));
        m.put("sentencesPerSecond", summary(rates));
        return m;
    }

    private static Map<String, Object> summary(List<Double> values) {
        double[] v = values.stream().mapToDouble(Double::doubleValue).sorted().toArray();
        Map<String, Object> m = Json.obj();
        m.put("n", v.length);
        m.put("median", v[v.length / 2]);
        m.put("p90", v[(int) Math.floor(v.length * 0.9)]);
        m.put("mean", Arrays.stream(v).average().orElse(0));
        m.put("min", v[0]);
        m.put("max", v[v.length - 1]);
        return m;
    }

    private static Map<String, Object> hardware() {
        Map<String, Object> m = Json.obj();
        m.put("os", System.getProperty("os.name") + " " + System.getProperty("os.version"));
        m.put("arch", System.getProperty("os.arch"));
        m.put("cpu", cpuName());
        m.put("availableProcessors", Runtime.getRuntime().availableProcessors());
        m.put("java", System.getProperty("java.vm.vendor") + " " + System.getProperty("java.runtime.version"));
        m.put("maxHeapMiB", Runtime.getRuntime().maxMemory() / 1048576);
        return m;
    }

    private static String cpuName() {
        if (!System.getProperty("os.name").startsWith("Mac")) {
            return "unknown";
        }
        try {
            Process p = new ProcessBuilder("/usr/sbin/sysctl", "-n", "machdep.cpu.brand_string").start();
            String name = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
            p.waitFor();
            return name.isEmpty() ? "unknown" : name;
        } catch (IOException | InterruptedException e) {
            return "unknown";
        }
    }

    /** Peak resident set size of this process from getrusage(2), or -1 when unavailable. */
    @SuppressWarnings("restricted")
    static long peakRssBytes() {
        try {
            Linker linker = Linker.nativeLinker();
            MethodHandle getrusage = linker.downcallHandle(linker.defaultLookup().find("getrusage").orElseThrow(),
                    FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.JAVA_INT, ValueLayout.ADDRESS));
            try (Arena arena = Arena.ofConfined()) {
                MemorySegment usage = arena.allocate(256);
                int rc = (int) getrusage.invokeExact(0, usage);
                if (rc != 0) {
                    return -1;
                }
                // struct rusage: two 16-byte timevals, then long ru_maxrss (bytes on macOS, KiB on Linux).
                long maxrss = usage.get(ValueLayout.JAVA_LONG, 32);
                return System.getProperty("os.name").startsWith("Mac") ? maxrss : maxrss * 1024;
            }
        } catch (Throwable t) {
            return -1;
        }
    }

    private static double ms(long nanos) {
        return nanos / 1e6;
    }

    /**
     * Standalone entry point.
     *
     * @param args optional model directory
     * @throws IOException if the model cannot be read
     */
    public static void main(String[] args) throws IOException {
        Path dir = args.length > 0 ? Path.of(args[0]) : TestModel.directory();
        System.out.println(Json.writePretty(run(dir)));
    }
}
