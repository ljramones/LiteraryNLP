# LIT-002 performance report (0.2.0 release candidate)

06 step 6 asks for full scoped recomputation against a cached immutable base, with no fine-grained
dependency index. Each recomputation counts analysis calls, records replayed, diff cost, allocations and
serialization, and checks that canonical results are equal. Profiling is separate from measurement.
Routine p95 above 1.5 s must be investigated; the aim is 500 ms. Neither threshold is a release claim
before measurement.

## What is measured

`bench.Lit002Benchmark` (run by `scripts/perf-campaign.sh`) times one **routine recomputation**: what
LiteraryNLP does after the author changes the text or records a decision. The steps are:

1. **project**: the retrospective scope over the source snapshot.
2. **analysis**: the rules analyzer through its provider, as a full recomputation (one analysis call).
3. **ledger**: replay of every journal record (`Ledger.fold`), with K5 alignment of every premise through
   the committed revision lineage.
4. **questions**: the released `Interview.state` (retrospective, editorial checks) and `Interview.questions`.
5. **serialize**: K1 canonical JSON of the full analysis plus every decision state, followed by a K2
   `run-result.v1` digest.

The digest is the **canonical result**. Equal inputs must give equal digests, both across observations
in one JVM and across launches. Decisions are keyed by journal sequence because entry IDs carry the
store's random identity.

Workload: `SyntheticNovel` (seed 42) has 12 recurring characters, three of whom share the surname Hale.
Every paragraph names one or two of them, so frequent names dominate. It also has dialogue with and
without speech tags, honorifics, dates, travel and kinship. Twenty author decisions are anchored on
dialogue lines. The warm runs alternate between the base text and an edited revision containing one
insertion, punctuation change, deletion, move and negation.

## Environment

| | |
| --- | --- |
| Machine | Apple M4 Max, 16 cores, 128 GiB, macOS 27.0.1 |
| JVM | OpenJDK 64-Bit Server VM 25.0.4+7-LTS, G1, no preview features |
| Heap | `-Xmx4g` (100k words), `-Xmx24g` (1M words) |
| Machine load | 1-minute load average recorded with every observation: 1.2–3.3 on 16 cores in the release-candidate runs, 2.6–4.8 in the first campaign (other user processes were active) |
| Isolation | Runs one at a time; classes copied before the campaign so that a rebuild cannot change what is measured; JFR in a separate run |
| Memory | Peak RSS from `/usr/bin/time -l`; peak heap from the JVM memory pools; allocation per operation from the thread allocation counter |

## Results at the release-candidate code (`1057806`, after the profiling fix)

### 100k words (100,249 words, 20 chapters, 20 decisions)

| Measure | n | min | median | p95 | max |
| --- | ---: | ---: | ---: | ---: | ---: |
| Cold launch, whole routine recomputation | 5 | 1,469 ms | 1,481 ms | 1,494 ms | 1,494 ms |
| **Warm routine recomputation** | 30 | 527 ms | **553 ms** | **591 ms** | 597 ms |
| · project | 30 | 6 | 7 | 7 | 7 ms |
| · analysis (1 call) | 30 | 103 | 104 | 116 | 116 ms |
| · ledger replay (27 records, 20 alignments) | 30 | 0 | 0 | 1 | 1 ms |
| · questions (`Interview.state`, 1,930 questions) | 30 | 259 | 263 | 275 | 276 ms |
| · serialization (33.5 MB canonical JSON + digest) | 30 | 155 | 178 | 193 | 203 ms |
| First reading at every boundary (20 analyses, 1 worker) | 5 | 1,950 ms | 1,960 ms | 2,018 ms | 2,018 ms |

| Counter (per warm recomputation) | Value |
| --- | --- |
| analysis calls | 1 (full scoped recomputation; no index) |
| records replayed | 27 |
| alignments / diff tokens | 20 / 0 (the edits are outside the anchored lines, so the prefix/suffix fast path aligns them without a token diff) |
| allocation | 914 MiB |
| serialized bytes | 33.5 MB |
| peak heap / peak RSS | 3,531 MiB / 3,856 MiB (warm, `-Xmx4g`); cold 950 MiB / about 1,160 MiB |
| canonical results | equal: across 30 warm observations (one digest per revision) and across 5 cold launches (one digest, equal to the warm base digest) |

**Finding:** the routine p95 is 591 ms. That is below the 1.5 s investigation threshold but above the
500 ms aim. Serialization (178 ms) is the benchmark's own canonical encoding of the complete 33.5 MB
analysis. It is counted because the commission asks for it, but a consumer that does not re-encode the
whole analysis on every change would not pay it.

### 1M-word stress (1,000,701 words, 50 chapters, 20 edits, 20 decision scenarios)

| Measure | n | min | median | p95 | max |
| --- | ---: | ---: | ---: | ---: | ---: |
| Recomputation after each of 20 decisions (1–20 records) | 20 | 35.3 s | 43.1 s | 51.6 s | 52.6 s |
| · analysis | 20 | 1.76 | 1.86 | 2.05 | 2.20 s |
| · questions (`Interview.state`, 18,555 questions) | 20 | 31.4 | 39.5 | 47.7 | 48.7 s |
| · serialization (335 MB) | 20 | 1.58 | 1.81 | 2.03 | 2.06 s |
| · ledger replay | 20 | 0 | 0 | 0 | 1 ms |
| · journal append of the decision | 20 | 14 | 18 | 21 | 29 ms |
| Recomputation after each of 20 edits (insertion, punctuation, deletion, move, negation × 4) | 20 | 42.9 s | 46.2 s | 48.2 s | 49.2 s |
| · ledger replay (20 decisions, aligned through up to 20 revisions; 20–400 alignments) | 20 | 0 | 2 | 4 | 9 ms |

| Counter | Value |
| --- | --- |
| analysis calls | 1 per recomputation |
| allocation | about 10 GB per recomputation |
| peak heap / peak RSS | 15,993 MiB / 13.8 GiB (`-Xmx24g`) |
| canonical results | one per state, all different as expected: each decision and edit changes the result (20 distinct edit results) |
| whole run | 1,844 s wall (first campaign: 3,953 s) |

**Finding:** at 1M words the routine recomputation is still superlinear. It grows about 80× for 10×
the text, almost all of it in the released editorial checks inside `Interview.state` (39–42 s; analysis
is 1.8 s). The aims are routine figures at 100k words. These stress results are reported as measured,
with the cause identified below.

## Profiling (JFR, separate run)

`jfr view hot-methods` and inclusive-stack aggregation of the 10-observation profiling run at `1f37b79`
(the recording is not committed):

| Inclusive share of the profile | Frame | Cause |
| --- | --- | --- |
| 34% | `Retrospective.of` (via `Interview.state`) | |
| 17% | `IdentityView.group` | called per mention; scanned every entity to collect a group: **quadratic** |
| 16% | `CastAnalyzer$Run.longestName` (via `labelOf`) | rescanned every mention of an entity whenever a label was built: **quadratic** |
| 19% | `EditorialChecks.run` | `promises` compares every promise with every later event; `age` and `travel` scan the timeline per finding |
| 14% | `CanonicalJson.write` | benchmark serialization |

Fix (`f28a41a`): groups are computed once after the identity view is built, because the view never
changes afterwards. The longest name is scanned incrementally, because mention lists are append-only.
Equivalence was proven before the change was kept:

- `scripts/equivalence/check.sh` ran five released CLI commands on three synthetic books (20k–300k
  words) and the five invented stories with both builds. Of the 48 outputs, 0 differed. `questions --json`
  was compared as JSON values, because its member order already varied between launches in 0.1.0 (see
  `CHARACTERIZATION.md`).
- `IdentityViewGroupTest` checks the groups against the brute-force definition.
- The cold canonical result digest is identical before and after.

Effect at 100k words (warm, 30 observations each):

- median 833 → 553 ms;
- p95 867 → 591 ms;
- analysis 181 → 104 ms;
- questions 460 → 263 ms.

After the fix, the campaign's own profiling run at `1057806` shows `IdentityView.group` at 0.1% and
`longestName` at 0.0%. The routine recomputation is now led by `EditorialChecks.run` at 44% inclusive
(promises 17%, age 14%, travel 10%), then analysis at 23% and serialization at 19%. These are the next targets. Each needs an event or timeline index
inside released editorial logic, together with its own equivalence proof. That work is left for a later
increment rather than squeezed into this one.

## First campaign, kept for comparison (`1f37b79`, before the fix)

| Measure | n | median | p95 | max |
| --- | ---: | ---: | ---: | ---: |
| 100k cold launch | 5 | 1,815 ms | 1,865 ms | 1,865 ms |
| 100k warm routine recomputation | 30 | 833 ms | 867 ms | 878 ms |
| · analysis / questions / serialization | 30 | 181 / 460 / 182 ms | 190 / 474 / 200 ms | |
| 100k first reading at every boundary | 5 | 2,901 ms | 2,921 ms | 2,921 ms |
| 1M decision scenario recomputation | 20 | 97.9 s | 106.5 s | 114.1 s |
| 1M edit recomputation | 20 | 94.6 s | 99.5 s | 100.6 s |
| · 1M analysis / questions | 40 | about 17–19 s / 76–79 s | | |
| 1M peak heap / peak RSS | | 13,983 MiB / 13.4 GiB | | |

The first campaign's five cold launches had five different result digests. The cause was the store
identity in entry IDs, not the analysis. Keying decisions by journal sequence fixed it; the re-run shows
one digest.

## Missing workloads and limits

- **Notices under load:** no stress edit touched an anchored line, so 0 notices were produced under
  load. Notice behaviour is proven functionally by `RevisionScenarioTest` and demo step 7, not measured
  at scale.
- **Workloads:** one synthetic generator and one machine. There are no real manuscripts (forbidden) and
  no second platform.
- **Machine load:** other user processes ran during the campaigns (load average up to 4.8 on 16 cores).
  The load is recorded with every observation.
- **Interpretation:** timings are wall-clock in one process. They are not a release claim.
