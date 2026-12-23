package org.dynamisengine.literarynlp.cli;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.dynamisengine.literarynlp.analysis.Analysis;
import org.dynamisengine.literarynlp.analysis.Analyzer;
import org.dynamisengine.literarynlp.cast.CastAnalyzer;
import org.dynamisengine.literarynlp.editorial.Finding;
import org.dynamisengine.literarynlp.booknlp.BookNlpImport;
import org.dynamisengine.literarynlp.editorial.Setting;
import org.dynamisengine.literarynlp.eval.BookNlpComparison;
import org.dynamisengine.literarynlp.eval.EvaluationSuite;
import org.dynamisengine.literarynlp.interview.Decision;
import org.dynamisengine.literarynlp.interview.DecisionLog;
import org.dynamisengine.literarynlp.interview.Interview;
import org.dynamisengine.literarynlp.interview.Question;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.reading.FirstReading;
import org.dynamisengine.literarynlp.reading.Journal;
import org.dynamisengine.literarynlp.reading.Reinterpretation;
import org.dynamisengine.literarynlp.reading.Retrospective;
import org.dynamisengine.literarynlp.source.Book;
import org.dynamisengine.literarynlp.source.BookJson;
import org.dynamisengine.literarynlp.source.Citation;
import org.dynamisengine.literarynlp.source.CitationCheck;
import org.dynamisengine.literarynlp.source.Citations;
import org.dynamisengine.literarynlp.source.Evidence;
import org.dynamisengine.literarynlp.source.PlainTextBook;
import org.dynamisengine.literarynlp.source.PlainTextExport;
import org.dynamisengine.literarynlp.source.QuoteLocator;

/**
 * Command-line interface. Every command reads local files only and writes JSON or plain text; none
 * uses the network.
 */
public final class Main {
    private static final String USAGE = """
            literarynlp <command> [arguments]

            Reading
              analyze <book> [--mode cautious|faithful] [--out file]     whole-text analysis (JSON)
              first-reading <book> [--out file]                          one journal per chapter (JSONL)
              retrospective <book> [--setting s] [--decisions log] [--out file]
              check <book> [--setting s] [--decisions log]               editorial findings

            Interview
              questions <book> [--setting s] [--decisions log] [--top n] [--effects n] [--json]
              show <book> --question id [--setting s] [--decisions log]  passages, explanations and effects
              decide <book> --question id --type CONFIRM|CORRECT|DEFER|DELIBERATELY_AMBIGUOUS
                     [--answer explanation] [--speaker entity] [--entity entity] [--note text]
                     --decisions log [--setting s]
              revoke <book> --decision id --decisions log [--note text] [--setting s]
              replay <book> --decisions log [--setting s]                status of every decision

            Citations
              cite <book> --text "exact words" [--in scope] [--occurrence n]
              verify <book> <citations.json|.jsonl>
              export-text <book> <out.txt>                               plain text plus manifest

            Sources
              manifest <source-dir> [--export new-file] [--migrate recorded-digest]
                     validate a source directory's manifest.json: encoding, digests and extension counts
                     (extension values are private and never printed); --export writes the exchanged
                     form to a new file (never overwrites); --migrate verifies a release-candidate digest

            Qualification
              eval <fixtures-dir> [--out file] [--stories dev|confirmation|independent|all] [--reference dir]
              import-booknlp <book> <input.txt> <booknlp-output-dir> <book-id> [--labels file]
              benchmark [--words 100000] [--chapters 20] [--seed 42] [--warm 5] [--effects 10] [--out file]

            0.2.0 demonstration
              demo [--dir empty-dir] [--keep]   LIT-002 acceptance scenario on a disposable store (exit 0 = all hold)

            <book> is a literarynlp.book.v1 JSON file, or a .txt file (paragraphs separated by blank
            lines; a line starting with '#' or 'Chapter' starts a chapter).
            """;

    private final PrintStream out;
    private final PrintStream err;

    private Main(PrintStream out, PrintStream err) {
        this.out = out;
        this.err = err;
    }

    /** Entry point. */
    public static void main(String[] args) {
        int code = run(args, System.out, System.err);
        if (code != 0) {
            System.exit(code);
        }
    }

    /** Runs a command and returns the exit code. */
    public static int run(String[] args, PrintStream out, PrintStream err) {
        if (args.length == 0 || args[0].equals("--help") || args[0].equals("help")) {
            out.print(USAGE);
            return args.length == 0 ? 2 : 0;
        }
        try {
            return new Main(out, err).dispatch(args[0], Args.parse(args, 1));
        } catch (IllegalArgumentException | IllegalStateException e) {
            err.println("error: " + e.getMessage());
            return 2;
        } catch (IOException e) {
            err.println("error: " + e.getMessage());
            return 1;
        }
    }

    private int dispatch(String command, Args a) throws IOException {
        return switch (command) {
            case "analyze" -> analyze(a);
            case "first-reading" -> firstReading(a);
            case "retrospective" -> retrospective(a);
            case "check" -> check(a);
            case "questions" -> questions(a);
            case "show" -> show(a);
            case "decide" -> decide(a);
            case "revoke" -> revoke(a);
            case "replay" -> replay(a);
            case "cite" -> cite(a);
            case "verify" -> verify(a);
            case "export-text" -> exportText(a);
            case "manifest" -> manifest(a);
            case "eval" -> eval(a);
            case "import-booknlp" -> importBookNlp(a);
            case "benchmark" -> benchmark(a);
            case "demo" -> demo(a);
            default -> throw new IllegalArgumentException("unknown command '" + command + "'\n" + USAGE);
        };
    }

    // ----------------------------------------------------------------------------------- commands

    private int analyze(Args a) throws IOException {
        Book book = book(a.positional(0));
        CastAnalyzer.Mode mode = "faithful".equals(a.option("mode", "cautious")) ? CastAnalyzer.Mode.BOOKNLP_FAITHFUL
                : CastAnalyzer.Mode.CAUTIOUS;
        Analysis analysis = Analyzer.analyze(book, mode, null);
        emit(a, Json.writePretty(analysis.toJson()));
        return 0;
    }

    private int firstReading(Args a) throws IOException {
        Book book = book(a.positional(0));
        StringBuilder sb = new StringBuilder();
        for (Journal j : FirstReading.read(book)) {
            sb.append(Json.write(j.toJson())).append('\n');
        }
        emit(a, sb.toString());
        return 0;
    }

    private int retrospective(Args a) throws IOException {
        Interview.State s = state(a);
        if (a.has("out")) {
            emit(a, Json.writePretty(s.view().toJson()));
            return 0;
        }
        out.println("Retrospective reading of " + s.analysis().book().documentId() + " ("
                + s.log().size() + " decision(s) in the log)");
        out.println();
        out.println("What the first reading supported, and what changed:");
        for (Reinterpretation r : s.view().reinterpretations()) {
            out.println("  [" + r.kind() + "] cause " + r.cause() + (r.causeRef() != null ? " " + r.causeRef() : ""));
            out.println("    first reading (chapters " + r.chapters() + "): " + r.firstReading());
            out.println("    retrospective: " + r.retrospective());
            for (Evidence e : r.evidence()) {
                out.println("      " + e.citation().locator() + " “" + e.citation().text() + "”");
            }
        }
        out.println();
        out.println("The first-reading journals are not changed by any decision.");
        return 0;
    }

    private int check(Args a) throws IOException {
        Interview.State s = state(a);
        for (Finding f : s.view().findings()) {
            out.println(f.severity() + "  " + f.kind() + "  " + f.message());
            for (Evidence e : f.evidence()) {
                out.println("    " + e.citation().locator() + " “" + e.citation().text() + "”  (" + e.note() + ")");
            }
        }
        return 0;
    }

    private int questions(Args a) throws IOException {
        Interview.State s = state(a);
        int top = Integer.parseInt(a.option("top", "20"));
        int effects = Integer.parseInt(a.option("effects", String.valueOf(top)));
        List<Question> qs = Interview.questions(s, effects);
        if (a.has("json")) {
            List<Object> list = new ArrayList<>();
            for (Question q : qs.subList(0, Math.min(top, qs.size()))) {
                list.add(q.toJson());
            }
            emit(a, Json.writePretty(list));
            return 0;
        }
        int n = 0;
        for (Question q : qs) {
            if (n++ >= top) {
                break;
            }
            out.printf(Locale.ROOT, "%2d. [%s %.1f%s] %s%n", n, q.kind(), q.score(),
                    q.status().equals("DEFERRED") ? " deferred" : "", q.prompt());
            out.println("    id: " + q.id());
        }
        return 0;
    }

    private int show(Args a) throws IOException {
        Interview.State s = state(a);
        Question q = Interview.withEffects(s, Interview.find(Interview.questions(s, 0), a.required("question")));
        out.println(q.prompt());
        out.println("  (" + q.rationale() + ")");
        out.println();
        out.println("Passages:");
        for (Evidence e : q.evidence()) {
            Citation c = e.citation();
            out.println("  " + c.locator() + "  " + e.rule() + (e.note() != null ? " — " + e.note() : ""));
            out.println("    “" + c.text() + "”");
            out.println("    in: " + context(s.analysis().book(), c));
        }
        out.println();
        out.println("Explanations:");
        for (Question.Explanation x : q.explanations()) {
            out.println("  " + x.id() + "  [" + x.type() + "]  " + x.text());
            for (String change : x.effect().changes()) {
                out.println("      → " + change);
            }
        }
        out.println();
        out.println("Answer with: decide <book> --question " + q.id() + " --type <TYPE> [--answer <id>] --decisions <log>");
        return 0;
    }

    private int decide(Args a) throws IOException {
        Interview.State s = state(a);
        Path log = Path.of(a.required("decisions"));
        Question q = Interview.find(Interview.questions(s, 0), a.required("question"));
        Decision.Type type = Decision.Type.valueOf(a.required("type").toUpperCase(Locale.ROOT));
        Map<String, String> custom = new LinkedHashMap<>();
        if (a.has("speaker")) {
            custom.put("speaker", a.option("speaker", null));
        }
        if (a.has("entity")) {
            custom.put("entity", a.option("entity", null));
        }
        Decision d = Interview.decide(s, q, type, a.option("answer", null), custom, a.option("note", ""));
        Question.Effect effect = Interview.effect(s, d);
        DecisionLog.append(log, d);
        out.println("Recorded " + d.id() + ": " + d.type() + (d.answer() != null ? " " + d.answer() : "") + " for " + q.id());
        for (String change : effect.changes()) {
            out.println("  → " + change);
        }
        out.println("The text and the first-reading journals are unchanged.");
        return 0;
    }

    private int revoke(Args a) throws IOException {
        Interview.State s = state(a);
        Path log = Path.of(a.required("decisions"));
        Decision d = Interview.revoke(s, a.required("decision"), a.option("note", ""));
        Question.Effect effect = Interview.effect(s, d);
        DecisionLog.append(log, d);
        out.println("Recorded " + d.id() + ": REVOKE " + d.revokes());
        for (String change : effect.changes()) {
            out.println("  → " + change);
        }
        return 0;
    }

    private int replay(Args a) throws IOException {
        Interview.State s = state(a);
        for (Decision d : s.log().decisions()) {
            DecisionLog.Status st = s.replay().status().get(d.id());
            String why = s.replay().reasons().get(d.id());
            out.println(d.id() + "  " + st + "  " + d.type() + "  " + d.questionId() + (why != null ? "  (" + why + ")" : ""));
        }
        return 0;
    }

    private int cite(Args a) throws IOException {
        Book book = book(a.positional(0));
        QuoteLocator.Request r = QuoteLocator.Request.of(a.required("text"));
        if (a.has("in")) {
            r = r.in(a.option("in", null));
        }
        if (a.has("occurrence")) {
            r = r.occurrence(Integer.parseInt(a.option("occurrence", "1")));
        }
        QuoteLocator.Resolution res = QuoteLocator.resolve(book, r);
        switch (res) {
            case QuoteLocator.Resolved ok -> {
                out.println(Json.writePretty(ok.citation().toJson()));
                return 0;
            }
            case QuoteLocator.Ambiguous amb -> {
                err.println("ambiguous: " + amb.candidates().size() + " matches; give --occurrence or --in");
                for (Citation c : amb.candidates()) {
                    err.println("  " + c.locator());
                }
                return 3;
            }
            case QuoteLocator.NotFound nf -> {
                err.println("not found: " + nf.reason());
                return 3;
            }
            case QuoteLocator.Rejected rj -> {
                err.println("rejected: " + rj.reason());
                return 3;
            }
        }
    }

    private int verify(Args a) throws IOException {
        Book book = book(a.positional(0));
        String text = BookJson.readStrictUtf8(Path.of(a.positional(1)));
        List<Map<String, Object>> cites = new ArrayList<>();
        if (a.positional(1).endsWith(".jsonl")) {
            for (String line : text.split("\n")) {
                if (!line.isBlank()) {
                    cites.add(Json.parseObject(line));
                }
            }
        } else {
            Object parsed = Json.parse(text);
            if (parsed instanceof List<?> l) {
                for (Object o : l) {
                    cites.add(Json.asObject(o));
                }
            } else {
                cites.add(Json.asObject(parsed));
            }
        }
        int bad = 0;
        for (Map<String, Object> c : cites) {
            CitationCheck check;
            String where;
            try {
                Citation citation = Citation.fromJson(c);
                where = citation.locator();
                check = Citations.verify(book, citation);
            } catch (RuntimeException e) {
                where = "?";
                check = new CitationCheck(CitationCheck.Status.MALFORMED, e.getMessage());
            }
            bad += check.status() == CitationCheck.Status.VALID ? 0 : 1;
            out.println(check.status() + "  " + where + "  " + check.reason());
        }
        return bad == 0 ? 0 : 4;
    }

    private int exportText(Args a) throws IOException {
        Book book = book(a.positional(0));
        PlainTextExport.Export ex = PlainTextExport.export(book);
        Path target = Path.of(a.positional(1));
        Files.write(target, ex.bytes());
        Path manifest = target.resolveSibling(target.getFileName() + ".manifest.json");
        Files.writeString(manifest, Json.writePretty(ex.manifest().toJson()) + "\n", StandardCharsets.UTF_8);
        out.println("wrote " + target.getFileName() + " and " + manifest.getFileName());
        return 0;
    }

    private int manifest(Args a) throws IOException {
        Path dir = Path.of(a.positional(0));
        org.dynamisengine.literarynlp.contract.Outcome<org.dynamisengine.literarynlp.scope.SourceSnapshot> loaded =
                org.dynamisengine.literarynlp.scope.SourceSnapshot.load(dir);
        if (loaded instanceof org.dynamisengine.literarynlp.contract.Outcome.Refused<?> r) {
            err.println("refused: " + r.status() + " " + r.reason());
            return 3;
        }
        org.dynamisengine.literarynlp.scope.SourceManifest m = loaded.value().manifest();
        Map<String, Object> report = new LinkedHashMap<>();
        report.put("schema", "literarynlp.manifest-report.v1");
        report.put("encoding", m.encoding());
        report.put("digest", m.digest().wire());
        if (m.hasExtensions()) {
            report.put("legacyDigest", m.legacyDigest().wire());
        }
        report.put("items", (long) m.items().size());
        report.put("extensionValues", m.extensionCount());
        report.put("extensionPrivacy", "private: kept, digested and exported, never printed or projected to a reader");
        if (a.has("migrate")) {
            var receipt = org.dynamisengine.literarynlp.scope.ManifestMigration.verify(m, a.option("migrate", ""));
            if (receipt instanceof org.dynamisengine.literarynlp.contract.Outcome.Refused<?> r) {
                err.println("refused: " + r.status() + " " + r.reason());
                return 3;
            }
            report.put("receipt", receipt.value().toCanonical());
            report.put("receiptDigest", receipt.value().digest().wire());
        }
        if (a.has("export")) {
            Path target = Path.of(a.option("export", ""));
            if (Files.exists(target, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
                err.println("error: " + target.getFileName() + " exists; an export never overwrites a file");
                return 2;
            }
            Files.write(target, org.dynamisengine.literarynlp.contract.CanonicalJson.write(m.toDocument()),
                    java.nio.file.StandardOpenOption.CREATE_NEW);
            report.put("exported", target.getFileName().toString());
        }
        out.println(new String(org.dynamisengine.literarynlp.contract.CanonicalJson.write(report), StandardCharsets.UTF_8));
        return 0;
    }

    private int eval(Args a) throws IOException {
        Path fixtures = Path.of(a.positional(0));
        Path reference = a.has("reference") ? Path.of(a.option("reference", null)) : null;
        Map<String, Object> report = EvaluationSuite.run(fixtures, a.option("stories", "dev"), reference);
        emit(a, Json.writePretty(report));
        return 0;
    }

    private int benchmark(Args a) throws IOException {
        Map<String, Object> report = org.dynamisengine.literarynlp.bench.Benchmark.run(
                Long.parseLong(a.option("seed", "42")), Integer.parseInt(a.option("words", "100000")),
                Integer.parseInt(a.option("chapters", "20")), Integer.parseInt(a.option("warm", "5")),
                Integer.parseInt(a.option("effects", "10")));
        emit(a, Json.writePretty(report));
        return 0;
    }

    private int demo(Args a) throws IOException {
        boolean temp = !a.has("dir");
        Path dir = temp ? Files.createTempDirectory("literarynlp-demo-") : Path.of(a.option("dir", null));
        int code = Lit002Demo.run(dir, out);
        if (temp && !a.has("keep")) {
            try (var walk = Files.walk(dir)) {
                walk.sorted(java.util.Comparator.reverseOrder()).forEach(f -> f.toFile().delete());
            }
            out.println("disposable directory removed");
        } else {
            out.println("working files kept in " + dir);
        }
        return code;
    }

    private int importBookNlp(Args a) throws IOException {
        Book book = book(a.positional(0));
        BookNlpImport.Result r = BookNlpImport.read(book, Path.of(a.positional(1)), Path.of(a.positional(2)), a.positional(3));
        out.println("input " + r.inputSha256() + " matches a fresh export: " + r.exportMatches());
        out.println("tokens verified " + r.tokensVerified() + "/" + r.tokens().size());
        r.tokenProblems().forEach(p -> out.println("  " + p));
        out.println("entities " + r.entities().size() + ", quotations " + r.quotes().size());
        if (a.has("labels")) {
            out.println(Json.writePretty(BookNlpComparison.score(book, r,
                    Json.parseObject(BookJson.readStrictUtf8(Path.of(a.option("labels", null)))))));
        }
        return r.valid() ? 0 : 4;
    }

    // ------------------------------------------------------------------------------------ helpers

    private Interview.State state(Args a) throws IOException {
        Book book = book(a.positional(0));
        Setting setting = a.has("setting") ? Setting.read(Path.of(a.option("setting", null))) : Setting.EMPTY;
        DecisionLog log = a.has("decisions") ? DecisionLog.read(Path.of(a.option("decisions", null))) : DecisionLog.empty();
        Analysis analysis = Analyzer.analyze(book);
        return Interview.state(analysis, FirstReading.read(book), setting, log);
    }

    static Book book(String path) throws IOException {
        Path p = Path.of(path);
        if (path.endsWith(".txt")) {
            String name = p.getFileName().toString().replaceFirst("\\.txt$", "")
                    .toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]+", "-");
            return PlainTextBook.read(p, name.isEmpty() ? "book" : name);
        }
        return BookJson.read(p);
    }

    private static String context(Book book, Citation c) {
        String text = book.paragraph(c.paragraphId()).orElseThrow().text();
        int from = Math.max(0, c.start() - 60);
        int to = Math.min(text.length(), c.end() + 60);
        return (from > 0 ? "…" : "") + text.substring(from, c.start()) + "⟦" + text.substring(c.start(), c.end()) + "⟧"
                + text.substring(c.end(), to) + (to < text.length() ? "…" : "");
    }

    private void emit(Args a, String text) throws IOException {
        if (a.has("out")) {
            Files.writeString(Path.of(a.option("out", null)), text.endsWith("\n") ? text : text + "\n", StandardCharsets.UTF_8);
        } else {
            out.print(text.endsWith("\n") ? text : text + "\n");
        }
    }

    /** Parsed arguments: positionals and {@code --key value} options ({@code --flag} alone is "true"). */
    record Args(List<String> positionals, Map<String, String> options) {
        static Args parse(String[] args, int from) {
            List<String> pos = new ArrayList<>();
            Map<String, String> opts = new LinkedHashMap<>();
            for (int i = from; i < args.length; i++) {
                if (args[i].startsWith("--")) {
                    String key = args[i].substring(2);
                    if (i + 1 < args.length && !args[i + 1].startsWith("--")) {
                        opts.put(key, args[++i]);
                    } else {
                        opts.put(key, "true");
                    }
                } else {
                    pos.add(args[i]);
                }
            }
            return new Args(pos, opts);
        }

        String positional(int i) {
            if (i >= positionals.size()) {
                throw new IllegalArgumentException("missing argument " + (i + 1));
            }
            return positionals.get(i);
        }

        boolean has(String key) {
            return options.containsKey(key);
        }

        String option(String key, String fallback) {
            return options.getOrDefault(key, fallback);
        }

        String required(String key) {
            String v = options.get(key);
            if (v == null) {
                throw new IllegalArgumentException("missing --" + key);
            }
            return v;
        }
    }
}
