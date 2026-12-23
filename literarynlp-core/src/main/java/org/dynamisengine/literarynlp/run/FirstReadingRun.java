package org.dynamisengine.literarynlp.run;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.dynamisengine.literarynlp.analysis.Analysis;
import org.dynamisengine.literarynlp.cast.CastEntity;
import org.dynamisengine.literarynlp.cast.Mention;
import org.dynamisengine.literarynlp.contract.CanonicalJson;
import org.dynamisengine.literarynlp.contract.DigestDomain;
import org.dynamisengine.literarynlp.contract.Outcome;
import org.dynamisengine.literarynlp.contract.Status;
import org.dynamisengine.literarynlp.contract.TypedDigest;
import org.dynamisengine.literarynlp.editorial.Setting;
import org.dynamisengine.literarynlp.interview.DecisionLog;
import org.dynamisengine.literarynlp.interview.Interview;
import org.dynamisengine.literarynlp.interview.Question;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.provider.Provider;
import org.dynamisengine.literarynlp.provider.ProviderDescriptor;
import org.dynamisengine.literarynlp.provider.ProviderPlan;
import org.dynamisengine.literarynlp.provider.RulesAnalyzerProvider;
import org.dynamisengine.literarynlp.reading.Journal;
import org.dynamisengine.literarynlp.scope.Projection;
import org.dynamisengine.literarynlp.scope.Scope;
import org.dynamisengine.literarynlp.scope.SourceSnapshot;

/**
 * The deterministic first reading of one scope (EPI-03, K11, U13-independent evidence). Every visible
 * boundary is analysed physically on its own prefix projection, optionally on several workers; results
 * are assembled in reading order so the worker count cannot change them. Outputs are separated into
 * reader-visible channels (all canonical bytes) and a protected receipt.
 */
public final class FirstReadingRun {

    /** Reader-visible channel names, in a fixed order. */
    public static final List<String> CHANNELS = List.of("journal", "report", "questions", "ids", "diagnostics",
            "pagination", "export", "cache", "logs", "manifest");

    /** Questions per page. */
    public static final int PAGE_SIZE = 5;

    /**
     * Result of a run.
     *
     * @param projection the scoped projection
     * @param journals   one journal per visible boundary
     * @param analysis   analysis at the final boundary
     * @param questions  candidate questions (evidence questions; interpretive questions stay gated)
     * @param channels   reader-visible channels as canonical bytes
     * @param manifest   run manifest
     * @param receipt    protected receipt (timings)
     */
    public record Result(Projection projection, List<Journal> journals, Analysis analysis, List<Question> questions,
                         Map<String, byte[]> channels, RunManifest manifest, RunReceipt receipt) {
    }

    private FirstReadingRun() {
    }

    /**
     * Runs a first reading of a scope within a workspace.
     *
     * @param workspace the author's workspace; only the scope's universe snapshot is used
     * @param scope     the scope
     * @param plan      explicit plan; must select the rules analyzer
     * @param providers providers the caller makes available (discovered ones are never added)
     * @param workers   analysis threads, 1 or more
     * @param cache     visibility-domain cache
     */
    public static Outcome<Result> run(Workspace workspace, Scope scope, ProviderPlan plan, List<? extends Provider> providers,
                                      int workers, ScopedCache cache) {
        long t0 = System.nanoTime();
        SourceSnapshot snapshot = workspace.sources().get(scope.world());
        if (snapshot == null) {
            Outcome.Refused<Result> r = new Outcome.Refused<>(Status.OUT_OF_SCOPE, "no source for the scope's world");
            return scope.restricted() ? r.restricted() : r;
        }
        Outcome<Projection> projected = Projection.project(snapshot, scope);
        if (projected instanceof Outcome.Refused<Projection> r) {
            return r.as();
        }
        Projection projection = projected.value();
        Outcome<Map<ProviderDescriptor.Capability, Provider>> resolved = plan.resolve(providers);
        if (resolved instanceof Outcome.Refused<Map<ProviderDescriptor.Capability, Provider>> r) {
            return r.as();
        }
        Provider p = resolved.value().get(ProviderDescriptor.Capability.LINGUISTIC_ANNOTATION);
        if (!(p instanceof RulesAnalyzerProvider analyzer)) {
            return Outcome.refused(Status.PROVIDER_UNAVAILABLE, "the plan selects no linguistic annotation provider this run supports");
        }
        int n = projection.items().size();
        if (n == 0) {
            return Outcome.refused(Status.NO_MATCH, "no visible prose in the scope");
        }
        List<Analysis> analyses;
        try {
            analyses = analyseEveryBoundary(projection, analyzer, plan.maxInputBytes(), Math.max(1, workers));
        } catch (BudgetException e) {
            return Outcome.refused(Status.BUDGET_EXCEEDED, "projected input exceeds the plan's budget");
        }
        long t1 = System.nanoTime();
        List<Journal> journals = new ArrayList<>();
        for (int k = 0; k < n; k++) {
            journals.add(Journal.of(k + 1, analyses.get(k)));
        }
        Analysis last = analyses.getLast();
        Interview.State state = Interview.state(last, journals, Setting.EMPTY, DecisionLog.empty());
        List<Question> questions = Interview.questions(state, 0);

        Map<String, Object> journalChannel = new LinkedHashMap<>();
        journalChannel.put("schema", "literarynlp.first-reading.v1");
        List<Object> js = new ArrayList<>();
        for (Journal j : journals) {
            js.add(canonicalize(j.toJson()));
        }
        journalChannel.put("journals", js);

        Map<String, Object> report = report(projection, last, questions);
        Map<String, Object> questionChannel = new LinkedHashMap<>();
        List<Object> qs = new ArrayList<>();
        for (Question q : questions) {
            qs.add(canonicalize(q.toJson()));
        }
        questionChannel.put("questions", qs);

        Map<String, Object> ids = new LinkedHashMap<>();
        ids.put("work", projection.workId());
        ids.put("items", new ArrayList<Object>(projection.itemIds()));
        ids.put("entities", last.cast().entities().stream().map(e -> (Object) e.id()).toList());
        ids.put("mentions", last.cast().mentions().stream().map(m -> (Object) m.id()).toList());
        ids.put("questions", questions.stream().map(q -> (Object) q.id()).toList());

        List<Object> diagnostics = new ArrayList<>();
        diagnostics.add("projection " + projection.digest().prefix(16) + " items=" + n + " gaps=" + projection.gaps().size() + " complete="
                + projection.coverage().complete());
        diagnostics.add("analysed boundaries=" + n);
        diagnostics.add("questions=" + questions.size());

        Map<String, Object> pagination = new LinkedHashMap<>();
        List<Object> pages = new ArrayList<>();
        for (int off = 0; off < questions.size(); off += PAGE_SIZE) {
            Map<String, Object> pm = new LinkedHashMap<>();
            pm.put("token", pageToken(projection, off));
            pm.put("ids", questions.subList(off, Math.min(questions.size(), off + PAGE_SIZE)).stream()
                    .map(q -> (Object) q.id()).toList());
            pages.add(pm);
        }
        pagination.put("pages", pages);

        Map<String, Object> export = new LinkedHashMap<>();
        export.put("schema", "literarynlp.export.v1");
        export.put("include", List.of("report", "journals"));
        export.put("report", report);
        export.put("journals", js);
        byte[] exportBytes = CanonicalJson.write(export, CanonicalJson.Limits.OUTPUT);
        cache.put(projection.digest(), "report", CanonicalJson.write(report, CanonicalJson.Limits.OUTPUT));
        cache.put(projection.digest(), "journals", CanonicalJson.write(journalChannel, CanonicalJson.Limits.OUTPUT));

        List<Object> logs = new ArrayList<>();
        logs.add("plan " + plan.digest().wire());
        logs.add("provider " + analyzer.descriptor().ref());
        logs.addAll(diagnostics);

        Map<String, byte[]> channels = new LinkedHashMap<>();
        channels.put("journal", CanonicalJson.write(journalChannel, CanonicalJson.Limits.OUTPUT));
        channels.put("report", CanonicalJson.write(report, CanonicalJson.Limits.OUTPUT));
        channels.put("questions", CanonicalJson.write(questionChannel, CanonicalJson.Limits.OUTPUT));
        channels.put("ids", CanonicalJson.write(ids, CanonicalJson.Limits.OUTPUT));
        channels.put("diagnostics", CanonicalJson.write(diagnostics, CanonicalJson.Limits.OUTPUT));
        channels.put("pagination", CanonicalJson.write(pagination, CanonicalJson.Limits.OUTPUT));
        channels.put("export", exportBytes);
        channels.put("cache", CanonicalJson.write(cache.metadata(projection.digest())));
        channels.put("logs", CanonicalJson.write(logs, CanonicalJson.Limits.OUTPUT));
        Map<String, TypedDigest> outputs = new TreeMap<>();
        for (Map.Entry<String, byte[]> e : channels.entrySet()) {
            outputs.put(e.getKey(), TypedDigest.of(DigestDomain.EXPORT, e.getValue()));
        }
        Map<String, Object> config = new TreeMap<>();
        config.put("stages", new ArrayList<Object>(org.dynamisengine.literarynlp.analysis.Analyzer.STAGES));
        config.put("boundaries", "every visible item");
        config.put("questionEffects", 0L);
        RunManifest manifest = RunManifest.of("first-reading", projection, plan, config,
                projection.coverage().complete() ? "COMPLETE" : "PARTIAL",
                projection.coverage().complete() ? null : Status.UNKNOWN.wire(), outputs);
        channels.put("manifest", CanonicalJson.write(manifest.canonical(), CanonicalJson.Limits.OUTPUT));
        long t2 = System.nanoTime();
        Map<String, Long> timings = new LinkedHashMap<>();
        timings.put("analyse", (t1 - t0) / 1_000_000);
        timings.put("assemble", (t2 - t1) / 1_000_000);
        Result result = new Result(projection, List.copyOf(journals), last, List.copyOf(questions),
                java.util.Collections.unmodifiableMap(channels), manifest, RunReceipt.now(timings));
        if (!projection.coverage().complete()) {
            return new Outcome.Partial<>(result, Status.UNKNOWN,
                    projection.coverage().unavailable().stream().map(u -> "item " + u + " could not be read").toList());
        }
        return Outcome.complete(result);
    }

    private static final class BudgetException extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    private static List<Analysis> analyseEveryBoundary(Projection projection, RulesAnalyzerProvider analyzer, long budget,
                                                       int workers) {
        int n = projection.items().size();
        List<Callable<Analysis>> tasks = new ArrayList<>();
        for (int k = 1; k <= n; k++) {
            Projection prefix = projection.prefix(k);
            tasks.add(() -> {
                Outcome<Analysis> a = analyzer.analyze(prefix, budget);
                if (a instanceof Outcome.Refused<Analysis>) {
                    throw new BudgetException();
                }
                return a.value();
            });
        }
        if (workers == 1) {
            List<Analysis> out = new ArrayList<>();
            for (Callable<Analysis> t : tasks) {
                try {
                    out.add(t.call());
                } catch (BudgetException e) {
                    throw e;
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            }
            return out;
        }
        ExecutorService pool = Executors.newFixedThreadPool(workers);
        try {
            List<Future<Analysis>> fs = pool.invokeAll(tasks);
            List<Analysis> out = new ArrayList<>();
            for (Future<Analysis> f : fs) {
                out.add(f.get());
            }
            return out;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        } catch (ExecutionException e) {
            if (e.getCause() instanceof BudgetException b) {
                throw b;
            }
            throw new IllegalStateException(e.getCause());
        } finally {
            pool.shutdownNow();
        }
    }

    private static String pageToken(Projection p, int offset) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("kind", "page");
        m.put("projection", p.digest().wire());
        m.put("offset", (long) offset);
        return "pg" + TypedDigest.ofCanonical(DigestDomain.LOCAL_ID, m).prefix(16);
    }

    /** The evidence report: what the core established, and what it explicitly did not. */
    static Map<String, Object> report(Projection projection, Analysis a, List<Question> questions) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("schema", "literarynlp.evidence-report.v1");
        m.put("work", projection.workId());
        m.put("projection", projection.digest().wire());
        m.put("coverage", projection.canonical().get("coverage"));
        m.put("gaps", projection.canonical().get("gaps"));
        List<Object> cast = new ArrayList<>();
        for (CastEntity e : a.cast().entities()) {
            Map<String, Object> c = new LinkedHashMap<>();
            c.put("id", e.id());
            c.put("label", e.label());
            c.put("mentions", (long) e.mentionIds().size());
            cast.add(c);
        }
        m.put("cast", cast);
        long named = a.cast().mentions().stream().filter(x -> x.type() != Mention.Type.PRONOUN).count();
        m.put("namedOrNominalMentions", named);
        m.put("quotations", (long) a.cast().quotes().size());
        m.put("evidenceQuestions", (long) questions.size());
        Map<String, Object> reading = new LinkedHashMap<>();
        reading.put("status", "UNAVAILABLE");
        reading.put("reason", "no reader in the plan; the core is inference-free (AD-05)");
        reading.put("u13", "INCOMPLETE");
        m.put("literaryReading", reading);
        Map<String, Object> gate = new LinkedHashMap<>();
        gate.put("interpretiveInterview", "BLOCKED");
        gate.put("reason", "no sealed and presented literary assessment (AD-04)");
        gate.put("directCorrections", "PERMITTED");
        m.put("interview", gate);
        return m;
    }

    /**
     * The journal channel as JSON Lines (API-01): a header line {@code {"count":n,"schema":
     * "literarynlp.first-reading.v1"}}, then one canonical journal per boundary, written one line at a
     * time. Each journal line is byte-identical to that journal's element in the {@code journal} channel.
     *
     * @return the number of lines written, the header included
     */
    public static long writeJournalLines(Result result, java.io.OutputStream out) throws java.io.IOException {
        Map<String, Object> header = new LinkedHashMap<>();
        header.put("schema", "literarynlp.first-reading.v1");
        header.put("count", (long) result.journals().size());
        List<Object> lines = new ArrayList<>();
        lines.add(header);
        CanonicalJson.writeLines(lines, out, CanonicalJson.Limits.OUTPUT);
        long n = 1;
        for (Journal j : result.journals()) {
            n += CanonicalJson.writeLines(List.of(canonicalize(j.toJson())), out, CanonicalJson.Limits.OUTPUT);
        }
        return n;
    }

    /** Converts a 0.1.0 JSON tree to canonical values (doubles become strings). */
    @SuppressWarnings("unchecked")
    public static Object canonicalize(Object v) {
        return switch (v) {
            case null -> null;
            case Map<?, ?> m -> {
                Map<String, Object> out = new LinkedHashMap<>();
                for (Map.Entry<?, ?> e : m.entrySet()) {
                    out.put((String) e.getKey(), canonicalize(e.getValue()));
                }
                yield out;
            }
            case List<?> l -> {
                List<Object> out = new ArrayList<>();
                for (Object o : l) {
                    out.add(canonicalize(o));
                }
                yield out;
            }
            case Integer i -> (long) i;
            case Long l -> l;
            case Double d -> Json.write(d);
            case Float f -> Json.write(f.doubleValue());
            case java.math.BigDecimal d -> d.toPlainString();
            case Enum<?> e -> e.name();
            case org.dynamisengine.literarynlp.json.JsonWritable w -> canonicalize(w.toJson());
            default -> v;
        };
    }
}
