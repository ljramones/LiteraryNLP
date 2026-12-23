# Benchmarks

## Environment

| | |
|---|---|
| Hardware | Apple M4 Max, 16 cores, 128 GB |
| OS | macOS 27.0.1 (Darwin, arm64) |
| Java | Temurin 25.0.4+7-LTS (OpenJDK 64-Bit Server VM), no preview features |
| Build | Clean offline build: `mvn -o clean install` into an isolated repository (`.work/m2`), run from the installed jar (sha256 `6459170c…d823`) |
| Network | None during the runs; the core has no network code |

## Core library: 100k-word deterministic novel

`SyntheticNovel.generate(seed 42, 100,000 words, 20 chapters)` builds the same book every time
(revision `sha256:992da403…a4aa74`): 100,249 words, 4,693 paragraphs, with named characters, dialogue,
dates, travel and relative times so that every stage has work. Command:

```
/usr/bin/time -l java -Xmx4g -jar literarynlp-0.1.0.jar benchmark --words 100000 --chapters 20 --warm 5 --effects 3
```

"Cold" is the first analysis in a fresh JVM (class loading and JIT included). "Warm" is five further
analyses in the same JVM; each warm output is checked to be byte-identical to the cold one.

| Measure | `-Xmx4g` | `-Xmx1g` |
|---|---:|---:|
| Cold analysis, wall | 511 ms (196k words/s) | 510 ms |
| · segment / cast / times / events / relationships | 44 / 363 / 27 / 57 / 14 ms | |
| Warm analysis, median of 5 (best) | 258 ms (202 ms) = 389k words/s | 253 ms |
| · warm stages, last run | 12 / 154 / 7 / 24 / 4 ms | |
| Output: mentions / entities / quotes / events | 17,455 / 767 / 2,702 / 12,054 | same |
| Warm output identical to cold | yes | yes |
| First reading: 20 chapter journals (20 prefix analyses) | 1.85 s | 1.88 s |
| Retrospective + editorial checks | 1.18 s (2,993 findings) | 1.17 s |
| Interview: rank 1,930 questions | 17 ms | 16 ms |
| Interview: 3 questions with answer effects | 7.83 s (2.6 s each) | 7.79 s |
| Peak heap used (sum of pool peaks, upper bound) | 1,657 MiB | 986 MiB |
| Peak RSS (`/usr/bin/time -l`) | 1,894 MiB | 1,263 MiB |
| Whole process, wall | 13.1 s | 13.0 s |

Reading the numbers:

- Analysis is fast: a 100k-word novel takes about half a second cold and a quarter-second warm.
- **Effect previews are the slow path.** Each answer's effect is computed by replaying the whole
  retrospective with that answer, about 2.6 s per question at 100k words. The CLI's `questions` command
  computes effects only for the questions it shows (`--effects n`, default: the `--top` count). Making this incremental is the main
  performance task left.
- Memory follows the heap limit, because the JVM grows the heap lazily. The same run completes in a
  1 GB heap with the same timings.
- Before the last performance fix, the same benchmark spent minutes in linear paragraph lookups
  from the timeline queries. Paragraph lookup is now indexed, and the year and anchor queries are
  precomputed with a binary search. That change altered no score.

## No model loading in the core

The core loads no model files, so there is nothing to measure separately. The optional modules
measure their own loading:

| Module | Load | Steady state | Source |
|---|---|---|---|
| `literarynlp-onnx` (MiniLM, ONNX Runtime 1.32.0 CPU) | 0.66–0.74 s total: tokenizer.json 39–53 ms, native library 565–657 ms, session 34–53 ms | 0.81–0.95 ms per sentence (median); 1,830–2,440 sentences/s at batch 32; RSS +~280 MiB per session | `docs/ONNX.md` |
| `literarynlp-burrtoken` (BurrToken 1.1.0) | see `docs/BURRTOKEN.md` | see `docs/BURRTOKEN.md` | `docs/BURRTOKEN.md` |

Earlier speed claims for BurrToken were not repeated; only numbers measured here are reported.

## Python BookNLP, for scale (not a like-for-like comparison)

The reference runs of Python BookNLP 1.0.7 (small model, CPU) on the two invented stories, which have
660–805 tokens each, took 3.0–3.1 s wall and 660–718 MiB peak RSS per story, model loading included
(`reference/python-booknlp/runs/RUNS.md`). The Java core analyses either story in milliseconds.
BookNLP runs neural models and produces more output types, so this is a cost comparison, not a
quality one.

## Re-running

```
scripts/consumer-check.sh                       # clean build + isolated install + consumer test
JAR=.work/consumer-repo/org/dynamisengine/literarynlp/0.1.0/literarynlp-0.1.0.jar
/usr/bin/time -l java -Xmx4g -jar "$JAR" benchmark --words 100000 --chapters 20 --warm 5 --effects 3 --out bench.json
```

The 0.1.0 measurements above were taken at `v0.1.0` and are kept unchanged. To reproduce them exactly,
check out that tag.

## 0.2.0 (LIT-002): recomputation after a change

0.2.0 measures something different from 0.1.0. It times the **routine recomputation** that follows a
decision or an edit:

- projection;
- full analysis;
- replay of the decision journal with revision alignment;
- the released retrospective and questions;
- canonical serialization with a result digest.

Same machine and JVM as above. Full report: [lit-002/PERFORMANCE.md](lit-002/PERFORMANCE.md).

| 100k words, 20 decisions (release-candidate code) | n | median | p95 | max |
| --- | ---: | ---: | ---: | ---: |
| Warm routine recomputation | 30 | 553 ms | 591 ms | 597 ms |
| Cold launch | 5 | 1,481 ms | 1,494 ms | 1,494 ms |
| First reading at all 20 boundaries | 5 | 1,960 ms | 2,018 ms | 2,018 ms |

At 1M words (50 chapters, 20 decisions, 20 edits) one recomputation takes 43–46 s (median), with a p95
of 48–52 s, a 16 GiB peak heap and a 13.8 GiB peak RSS. Almost all of it is in the released editorial
checks, which grow superlinearly. The cause is identified in the report.

Re-running (results go to the ignored `.work/perf/`; the JFR recording is never committed):

```
mvn -o -q -pl literarynlp-core -am compile
scripts/perf-campaign.sh .work/perf
```
