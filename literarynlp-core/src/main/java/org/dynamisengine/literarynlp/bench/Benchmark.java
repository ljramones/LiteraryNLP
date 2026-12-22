package org.dynamisengine.literarynlp.bench;

import java.lang.management.ManagementFactory;
import java.lang.management.MemoryPoolMXBean;
import java.lang.management.MemoryType;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.dynamisengine.literarynlp.analysis.Analysis;
import org.dynamisengine.literarynlp.analysis.Analyzer;
import org.dynamisengine.literarynlp.cast.CastAnalyzer;
import org.dynamisengine.literarynlp.editorial.Setting;
import org.dynamisengine.literarynlp.interview.DecisionLog;
import org.dynamisengine.literarynlp.interview.Interview;
import org.dynamisengine.literarynlp.interview.Question;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.reading.FirstReading;
import org.dynamisengine.literarynlp.reading.Journal;
import org.dynamisengine.literarynlp.source.Book;

/**
 * Benchmarks the pipeline on a deterministic synthetic novel. The first analysis in a fresh JVM is
 * the cold run; later runs in the same JVM are warm. There are no models to load in the core, so
 * every figure is analysis time. Peak heap comes from the JVM's memory pools; peak process memory
 * must be measured from outside (for example {@code /usr/bin/time -l}).
 */
public final class Benchmark {
    private Benchmark() {
    }

    /** Runs the benchmark and returns a report. */
    public static Map<String, Object> run(long seed, int words, int chapters, int warmRuns, int effectQuestions) {
        Map<String, Object> report = Json.obj();
        long g0 = System.nanoTime();
        Book book = SyntheticNovel.generate(seed, words, chapters);
        long g1 = System.nanoTime();
        int wordCount = SyntheticNovel.wordCount(book);
        report.put("schema", "literarynlp.benchmark.v1");
        report.put("seed", seed);
        report.put("words", wordCount);
        report.put("chapters", book.chapters().size());
        report.put("paragraphs", book.paragraphs().size());
        report.put("bookRevision", book.revision());
        report.put("generationMs", ms(g1 - g0));
        report.put("environment", environment());
        resetPeaks();

        Map<String, Long> coldStages = new LinkedHashMap<>();
        long c0 = System.nanoTime();
        Analysis cold = Analyzer.analyze(book, CastAnalyzer.Mode.CAUTIOUS, coldStages);
        long c1 = System.nanoTime();
        Map<String, Object> coldRun = Json.obj();
        coldRun.put("wallMs", ms(c1 - c0));
        coldRun.put("wordsPerSecond", Math.round(wordCount / ((c1 - c0) / 1e9)));
        coldRun.put("stagesMs", stagesMs(coldStages));
        coldRun.put("mentions", cold.cast().mentions().size());
        coldRun.put("entities", cold.cast().entities().size());
        coldRun.put("quotations", cold.cast().quotes().size());
        coldRun.put("events", cold.events().size());
        report.put("coldAnalysis", coldRun);

        List<Double> warm = new ArrayList<>();
        Map<String, Long> warmStages = new LinkedHashMap<>();
        String reference = Json.write(cold.toJson());
        boolean identical = true;
        for (int i = 0; i < warmRuns; i++) {
            Map<String, Long> st = new LinkedHashMap<>();
            long w0 = System.nanoTime();
            Analysis a = Analyzer.analyze(book, CastAnalyzer.Mode.CAUTIOUS, st);
            long w1 = System.nanoTime();
            warm.add(ms(w1 - w0));
            if (i == warmRuns - 1) {
                warmStages = st;
                identical = reference.equals(Json.write(a.toJson()));
            }
        }
        Map<String, Object> warmRun = Json.obj();
        warmRun.put("runs", warmRuns);
        warmRun.put("wallMs", warm);
        double best = warm.stream().mapToDouble(Double::doubleValue).min().orElse(Double.NaN);
        double median = median(warm);
        warmRun.put("bestMs", best);
        warmRun.put("medianMs", median);
        warmRun.put("wordsPerSecondAtMedian", Math.round(wordCount / (median / 1000)));
        warmRun.put("lastRunStagesMs", stagesMs(warmStages));
        warmRun.put("outputIdenticalToCold", identical);
        report.put("warmAnalysis", warmRun);

        long f0 = System.nanoTime();
        List<Journal> journals = FirstReading.read(book);
        long f1 = System.nanoTime();
        Map<String, Object> fr = Json.obj();
        fr.put("journals", journals.size());
        fr.put("wallMs", ms(f1 - f0));
        fr.put("note", "one fresh analysis of each chapter prefix");
        report.put("firstReading", fr);

        long r0 = System.nanoTime();
        Interview.State state = Interview.state(cold, journals, Setting.EMPTY, DecisionLog.empty());
        long r1 = System.nanoTime();
        List<Question> qs = Interview.questions(state, 0);
        long r2 = System.nanoTime();
        List<Question> withEffects = Interview.questions(state, effectQuestions);
        long r3 = System.nanoTime();
        Map<String, Object> iv = Json.obj();
        iv.put("retrospectiveAndEditorialMs", ms(r1 - r0));
        iv.put("findings", state.view().findings().size());
        iv.put("reinterpretations", state.view().reinterpretations().size());
        iv.put("questions", qs.size());
        iv.put("questionsMs", ms(r2 - r1));
        iv.put("questionsWithEffects", Math.min(effectQuestions, withEffects.size()));
        iv.put("questionsWithEffectsMs", ms(r3 - r2));
        report.put("interview", iv);
        report.put("memory", memory());
        return report;
    }

    private static Map<String, Object> environment() {
        Map<String, Object> m = Json.obj();
        m.put("java", System.getProperty("java.version"));
        m.put("vm", System.getProperty("java.vm.name") + " " + System.getProperty("java.vm.version"));
        m.put("os", System.getProperty("os.name") + " " + System.getProperty("os.version") + " " + System.getProperty("os.arch"));
        m.put("processors", Runtime.getRuntime().availableProcessors());
        m.put("maxHeapMiB", Runtime.getRuntime().maxMemory() / (1024 * 1024));
        m.put("jvmArguments", ManagementFactory.getRuntimeMXBean().getInputArguments());
        return m;
    }

    private static void resetPeaks() {
        for (MemoryPoolMXBean p : ManagementFactory.getMemoryPoolMXBeans()) {
            p.resetPeakUsage();
        }
    }

    private static Map<String, Object> memory() {
        long peakHeap = 0;
        for (MemoryPoolMXBean p : ManagementFactory.getMemoryPoolMXBeans()) {
            if (p.getType() == MemoryType.HEAP && p.getPeakUsage() != null) {
                peakHeap += p.getPeakUsage().getUsed();
            }
        }
        Map<String, Object> m = Json.obj();
        m.put("peakHeapUsedMiB", Math.round(peakHeap / (1024.0 * 1024.0) * 10) / 10.0);
        m.put("note", "sum of per-pool peaks since the cold run began; an upper bound on simultaneous heap use");
        return m;
    }

    private static Map<String, Object> stagesMs(Map<String, Long> stages) {
        Map<String, Object> m = Json.obj();
        for (Map.Entry<String, Long> e : stages.entrySet()) {
            m.put(e.getKey(), ms(e.getValue()));
        }
        return m;
    }

    private static double ms(long nanos) {
        return Math.round(nanos / 1e5) / 10.0;
    }

    private static double median(List<Double> xs) {
        List<Double> s = new ArrayList<>(xs);
        s.sort(Double::compare);
        if (s.isEmpty()) {
            return Double.NaN;
        }
        int n = s.size();
        return n % 2 == 1 ? s.get(n / 2) : (s.get(n / 2 - 1) + s.get(n / 2)) / 2;
    }
}
