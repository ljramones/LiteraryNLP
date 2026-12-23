# LIT-002A performance (P1–P4)

## Summary

| Workload | Target | Stretch | Reference (correctness-fixed) | 0.2.0 (P2) | Speedup (p95) | Verdict |
| --- | --- | --- | --- | --- | --- | --- |
| 100k edited recomputation, warm **p95** | ≤500 ms | ≤350 ms | p95 591, median 550, max 596 ms | p95 **406**, median 369, max 433 ms | 1.46× | target met, stretch not met |
| 1M edited recomputation, warm **p95** | ≤10 s | ≤6 s | p95 66.4, median 53.3, max 67.5 s | p95 **5.51**, median 5.08, max 5.69 s | 12.1× | target and stretch met |
| 1M peak RSS | ≤10 GiB | ≤8 GiB | 13.25 GiB (`-Xmx24g`) | 13.11 GiB at `-Xmx24g`; **8.52 GiB at `-Xmx8g`** | | target met at `-Xmx8g`, stretch not met |

The verdicts use p95 for the latency targets, never the median.

- **Recommended heap for a 1M-word book:** `-Xmx8g`. The bounded-heap run cost no meaningful latency: p95 5.89 s (n=30) against 5.51 s at `-Xmx24g`.
- **Workload definition:** every target workload is the commission's synthetic book with 12 recurring names.
- **Varied cast:** the control with 1,000 distinct names is reported in the scaling table under its own heading.

Handoff figures (LIT-002 at 92f845f), for comparison:
- 100k warm: median 553, p95 591, max 597 ms; cold median 1,481 ms.
- 1M warm: median 43–46 s, p95 48–52 s.
- 1M peak RSS: 13.8 GiB.

The matched reference reproduces the 100k figures. At 1M it was slower and more variable than the handoff (see Load below).

## Builds compared

| Label | Commit | Contents | Classes digest |
| --- | --- | --- | --- |
| reference | `9c830dd` | 0.2.0 with every correctness fix (F1–F5, K5), no performance change | `7bb49dec47ae9a33` (core classes, sorted SHA-256 list) |
| reference, batch 1 | `d3f2a21` | F1–F5 without K5. Used for the 1M warm row and the profile. | |
| 0.2.0 (P2) | `98dc6af` | reference plus the editorial-check index | |

Both builds give **identical results** on every measured run:
- 100k and 1M warm: identical result digests, base and edited, across both builds and all runs.
- Scaling series: all 12 series gave identical digests (41 results each: 1 first observation, 20 decisions and 20 edits).
- The 60 CLI outputs: byte-identical (`STRICT=1 scripts/equivalence/check.sh`).
- `IndexedChecksEquivalenceTest`: the indexed and unindexed checks give byte-identical findings.

K5 only adds work when an anchor's in-place diff fails. The batch-1 1M row, measured without K5, has the same result digests as both builds.

## Intentional output changes (F1–F4, K5), listed separately

The performance comparison is between two builds that both carry these changes, so none of them appears as a performance difference. Against the LIT-002 handoff, outputs change on purpose:

- **F1:** manifests keep private, versioned extensions losslessly. Digests of manifests with extensions differ.
- **F2:** output order is deterministic at the source, not only sorted in the scorer.
- **F3:** no gender from honorifics, names, occupational, kinship or status labels. Cast gender, links and questions change where a label was the only cue.
- **F4:** the Orr/Kel option text is exactly "Yes, Kel means the cutting of the rope", and a narrated sighting is a positive control.
- **K5:** an intact paragraph moved within its item aligns as MOVED, not EDITED or SPLIT.

See [CORRECTIONS.md](CORRECTIONS.md).

## Workloads (kept distinct, P1)

| Workload | Reference | 0.2.0 (P2) | Notes |
| --- | --- | --- | --- |
| Cold startup + first recomputation, 100k, 5 launches | 1,456 / 1,533 / 1,537 / 1,559 / 1,581 ms | 875 / 877 / 901 / 905 / 911 ms | median 1,537 → 901 ms; RSS about 1.1 GB both |
| Full analysis, warm, 100k (median) | 113 ms | 125 ms | not changed by P2; the difference is within load noise |
| Questions and editorial checks, warm, 100k (median) | 253 ms | 51 ms | the P2 target |
| Serialization, warm, 100k (median) | 177 ms | 184 ms | not changed |
| Answer preview: 3 questions with effects, 100k, 3 launches | 3,115 / 3,145 / 3,369 ms | 804 / 813 / 820 ms | 0.1.0 `benchmark --words 100000 --chapters 20 --warm 5 --effects 3` |
| Questions, warm, 1M (median) | 49,070 ms | 613 ms | |
| Full analysis, warm, 1M (median) | 2,308 ms | 2,544 ms | |
| Serialization, warm, 1M (median) | 1,723 ms | 1,845 ms | |

First readings are a separate workload, excluded from the 1M warm rows (`--no-first-reading`). A first reading at each of six boundaries, 100k words, measured in the reference batch: median 2,080 ms.

## Scaling: 20 edits and 20 decisions per size (stress mode)

Each cell gives the median and p95 in ms over 20 edits and 20 decisions. The seed is 42 throughout. Chapters were 5, 10, 20, 30, 40 and 50, and the heap was 4g, 4g, 4g, 8g, 16g and 24g.

**12 recurring names (the target workload):**

| Words | Reference edit | 0.2.0 edit | Reference decision | 0.2.0 decision | RSS ref / 0.2.0 (GiB) |
| --- | --- | --- | --- | --- | --- |
| 10k | 45 / 50 | 46 / 50 | 52 / 93 | 54 / 83 | 2.25 / 2.22 |
| 50k | 217 / 247 | 183 / 211 | 230 / 335 | 190 / 296 | 3.01 / 2.84 |
| 100k | 556 / 611 | 361 / 385 | 560 / 690 | 369 / 496 | 3.74 / 4.06 |
| 250k | 2,252 / 2,349 | 951 / 1,003 | 2,251 / 2,354 | 979 / 1,203 | 3.65 / 3.86 |
| 500k | 9,252 / 11,000 | 2,122 / 2,248 | 9,259 / 10,191 | 2,145 / 2,322 | 7.35 / 7.25 |
| 1M | 51,687 / 62,803 | 4,974 / 5,238 | 51,728 / 59,216 | 5,101 / 5,694 | 15.47 / 14.39 |

**1,000 distinct names (varied-cast control):**

| Words | Reference edit | 0.2.0 edit | Reference decision | 0.2.0 decision | RSS ref / 0.2.0 (GiB) |
| --- | --- | --- | --- | --- | --- |
| 10k | 109 / 118 | 104 / 119 | 116 / 174 | 118 / 187 | 1.80 / 1.79 |
| 50k | 1,093 / 1,119 | 871 / 937 | 1,096 / 1,187 | 874 / 922 | 1.91 / 1.91 |
| 100k | 3,271 / 3,357 | 2,138 / 2,212 | 3,239 / 3,296 | 2,146 / 2,274 | 2.85 / 2.77 |
| 250k | 14,821 / 15,063 | 7,296 / 7,536 | 14,938 / 15,227 | 7,584 / 7,843 | 3.41 / 3.94 |
| 500k | 50,878 / 56,490 | 15,718 / 16,241 | 53,908 / 57,215 | 15,813 / 16,428 | 7.64 / 7.68 |
| 1M | 290,206 / 370,626 | 31,314 / 33,766 | 281,183 / 370,342 | 31,211 / 33,315 | 15.11 / 14.99 |

With 12 names, the 0.2.0 recomputation grows nearly linearly: 2.1 s at 500k and 5.0 s at 1M. The reference grew quadratically.

With 1,000 names, 0.2.0 is still 9× faster than the reference at 1M (about 31 s). The residual cost there is outside the editorial checks. A profile at 250k words with 1,000 names puts it in:
- name linking (`CastAnalyzer.Run.linkName`, with `HashMap` lookups and `containsAll`);
- the interview's form lookups (`Interview.soleEntityWithForm`, `IdentityView.labelEntity`).

Both scan every entity per mention or per form, so they grow with cast size times book length. This is a documented limitation of 0.2.0 for casts in the hundreds. It is not a release target. See the [release guide](RELEASE-GUIDE.md#limitations).

## Residual cost at the targets (P4)

- **100k, p95 406 ms:** misses the 350 ms stretch. About 360 ms of the median is analysis (125 ms) and canonical serialization of the whole result (184 ms); questions are 51 ms. Reaching 350 ms needs incremental analysis or serialization, which is outside P2.
- **1M, p95 5.51 s:** analysis (2.5 s) and serialization (1.8 s) dominate; questions take 0.6 s. The top hot spots of the reference profile (`EditorialChecks.promises`, `travel`, `age`, `sentenceSubject`) no longer appear in the 1M recomputation.
- **1M RSS:** each recomputation allocates about 10 GB of short-lived objects. G1 grows the heap towards `-Xmx`, so RSS follows the heap limit: 13.1 GiB at `-Xmx24g`, 8.5 GiB at `-Xmx8g` with no meaningful latency change. Reaching the 8 GiB stretch needs less allocation, not a smaller heap.
- **100k regression check:** there is no regression. Every 100k row is faster or unchanged.

## Method

- **Machine:** Apple M4 Max, 16 cores, macOS (aarch64); OpenJDK 64-Bit Server VM 25.0.4+7-LTS, G1, no preview features.
- **Benchmark:** `org.dynamisengine.literarynlp.bench.Lit002Benchmark`. Inputs are the deterministic synthetic book (`SyntheticNovel`, seed 42; `--cast 1000` for the control).
- **Recomputation:** projection, analysis, ledger replay, questions (the interview state including the editorial checks) and canonical serialization of the result.
- **Warm runs:** a single JVM, one warm-up, then 30 measured observations alternating base and edited revisions. The edited-only quantiles use the 15 edited observations.
- **Quantiles:** sorted values. The median is the middle value, or the mean of the two middle values when n is even. p95 is v[⌈0.95·n⌉ − 1]: the 29th of 30, and the maximum of 15 or 20.
- **Sample counts:**
  - cold: 5 launches per build;
  - warm 100k and 1M: 30 each;
  - scaling: 20 edits and 20 decisions per series;
  - answer preview: 3 launches per build.
- **RSS:** the `maximum resident set size` from `/usr/bin/time -l` for the whole process, in GiB (2³⁰ bytes).
- **Load:** the one-minute load average was recorded with every observation:
  - reference 1M: 4.1–12.3;
  - 0.2.0 1M: 4.1–6.1;
  - 100k: 4.5–6.1.
  Other work ran on the machine, so the variance is reported, not hidden. The reference 1M spread (41–68 s) is wider than the handoff's (43–52 s).
- **Run order:**
  1. reference batch 1 on `d3f2a21` (cold 100k, warm 100k, warm 1M, unmeasured profile);
  2. reference scaling on `9c830dd`, 12 names then 1,000;
  3. 0.2.0 on `98dc6af`: cold 100k, warm 100k, warm 1M, warm 1M at `-Xmx8g`, scaling, unmeasured profile;
  4. reference cold and warm 100k on `9c830dd` (the matched rows above);
  5. answer previews, reference then 0.2.0.
  Each run's order is logged in its `run-order.log`.
- **Profiles:** JFR `settings=profile` on separate, unmeasured runs.

## Commands

```bash
# build, then freeze the classes of each build to compare
mvn -o -pl literarynlp-core -am install -DskipTests
cp -R literarynlp-core/target/classes /path/to/classes-X

# the campaign: phases cold100k warm100k warm1m warm1m8g scaling jfr
scripts/lit002a/perf-campaign.sh <label> /path/to/classes-X /path/to/out "cold100k warm100k warm1m"

# single runs
java -Xmx4g  -cp classes org.dynamisengine.literarynlp.bench.Lit002Benchmark warm 100000 20 42 30 out.json
java -Xmx8g  -cp classes org.dynamisengine.literarynlp.bench.Lit002Benchmark warm 1000000 50 42 30 --no-first-reading out.json
java -Xmx24g -cp classes org.dynamisengine.literarynlp.bench.Lit002Benchmark stress 1000000 50 42 20 20 --cast 1000 out.json

# answer preview (the 0.1.0 benchmark)
java -Xmx4g -jar literarynlp-0.2.0.jar benchmark --words 100000 --chapters 20 --warm 5 --effects 3

# equivalence of two builds: 60 CLI outputs, byte for byte
STRICT=1 scripts/equivalence/check.sh /path/to/classes-ref /path/to/classes-new /path/to/out
```

The raw results (JSON per run, `time -l` output, run-order and campaign logs) are kept outside the repository because they contain local paths. The tables above summarize all of them.
