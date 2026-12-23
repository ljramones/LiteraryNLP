# Setup and commands

## Requirements

- JDK 25 (tested with Temurin 25.0.4). No preview features are used.
- Maven 3.9+ (tested with 3.10.3).
- Nothing else for the core: no Python, no GPU, no model files, no network at run time.

## Build the core

```
mvn -pl literarynlp-core -am install                 # first time; fetches Maven plugins and JUnit
mvn -o -pl literarynlp-core -am clean install        # afterwards, fully offline
java -jar literarynlp-core/target/literarynlp-0.2.0.jar     # prints the command list
```

The jar is `org.dynamisengine:literarynlp:0.2.0`, JPMS module `org.dynamisengine.literarynlp`.

### Isolated repository (as used for qualification)

To keep LiteraryNLP out of `~/.m2`, install into a repository inside the project and use `~/.m2`
read-only for plugins:

```
mvn -o -Dmaven.repo.local=$PWD/.work/m2 -Dmaven.repo.local.tail=$HOME/.m2/repository \
    -pl literarynlp-core -am clean install
```

`scripts/consumer-check.sh` does this from clean into `.work/consumer-repo`, then builds and tests
`examples/consumer` against that repository. It reads the class path Surefire used and fails unless
the LiteraryNLP jar on it is the one just built and installed there, so the check stays isolated even
when a LiteraryNLP release is also installed in `~/.m2`.

## Optional modules

Each is a Maven profile. Each depends on the core installed in the same repository (above).

| Profile | One-time setup | Test |
|---|---|---|
| `burrtoken` | `scripts/setup-burrtoken.sh` (offline: verifies and installs the staged BurrToken 1.1.0 jars into `.work/`) | `mvn -o -Dmaven.repo.local=$PWD/.work/m2 -Dmaven.repo.local.tail=$HOME/.m2/repository -Pburrtoken -pl literarynlp-burrtoken test` |
| `onnx` | A local all-MiniLM-L6-v2 ONNX export (by default the Chroma cache, or `-Dliterarynlp.onnx.model=<dir>`). Optional parity tooling: `LITNLP_ALLOW_DOWNLOADS=1 scripts/setup-onnx-parity.sh` | `… -Ponnx -pl literarynlp-onnx test` (model-dependent tests skip when no model is found) |
| `eval` | `LITNLP_ALLOW_DOWNLOADS=1 scripts/setup-opennlp-models.sh` (OpenNLP models into `.work/opennlp-models`, hash-verified) | `… -Peval -pl literarynlp-eval test` |

The Python BookNLP reference runs are already committed under `reference/python-booknlp/runs/`.
Re-creating them is optional: `LITNLP_ALLOW_DOWNLOADS=1 reference/python-booknlp/setup.sh`, then
`reference/python-booknlp/run.sh` (isolated uv environment, CPU, offline after setup).

Every script that can download refuses to unless `LITNLP_ALLOW_DOWNLOADS=1` is set, and keeps
its caches under `.work/` (git-ignored).

## Input

A book is either `literarynlp.book.v1` JSON (`documentId`, `title`, chapters with paragraph ids and
exact text) or a `.txt` file: blank lines separate paragraphs, and a line starting with `#` or
`Chapter` starts a chapter (ids become `ch1.p1`, `ch1.p2`, …). A setting (story bible) is
`literarynlp.setting.v1` JSON: calendar, places with hemisphere and climate, travel minimums,
approved spellings, aliases and variants. See `fixtures/dev/` for both.

## Commands

`L="java -jar literarynlp-core/target/literarynlp-0.2.0.jar"`

| Command | What it does |
|---|---|
| `$L analyze <book> [--mode cautious\|faithful] [--out f]` | Whole-text analysis as JSON |
| `$L first-reading <book> [--out f]` | One journal per chapter (JSONL), with no author knowledge |
| `$L retrospective <book> [--setting s] [--decisions log] [--out f]` | Whole-book view with each reinterpretation and its cause |
| `$L check <book> [--setting s] [--decisions log]` | Editorial findings (spelling, travel, age, season, era, promises) |
| `$L questions <book> [--setting s] [--decisions log] [--top n] [--effects n] [--json]` | Ranked open questions |
| `$L show <book> --question id …` | A question's passages, explanations and the effect of each answer |
| `$L decide <book> --question id --type CONFIRM\|CORRECT\|DEFER\|DELIBERATELY_AMBIGUOUS [--answer x] [--speaker e] [--entity e] [--note t] --decisions log` | Append an answer |
| `$L revoke <book> --decision id --decisions log [--note t]` | Append a revocation |
| `$L replay <book> --decisions log [--setting s]` | Status of every decision against the current text (ACTIVE, STALE, ORPHANED, …) |
| `$L cite <book> --text "exact words" [--in scope] [--occurrence n]` | Make a citation; exit 3 if the words are ambiguous in the scope |
| `$L verify <book> <citations.json\|.jsonl>` | Check citations against the text; exit 4 on any failure |
| `$L export-text <book> <out.txt>` | Plain text plus a manifest (for external tools such as Python BookNLP) |
| `$L eval <fixtures> [--stories dev\|confirmation\|all] [--reference dir] [--out f]` | Qualification scores |
| `$L import-booknlp <book> <input.txt> <booknlp-dir> <book-id> [--labels f]` | Import and verify Python BookNLP output |
| `$L benchmark [--words n] [--chapters n] [--seed n] [--warm n] [--effects n] [--out f]` | Deterministic synthetic-novel benchmark |

Exit codes: 0 success, 1 I/O error, 2 usage error, 3 ambiguous citation, 4 verification failure.

The full walkthrough is in [DEMO.md](DEMO.md).
