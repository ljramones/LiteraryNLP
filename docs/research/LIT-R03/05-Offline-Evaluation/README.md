# 05 — Offline evaluation (R03 run)

Everything in this folder is self-authored, standard-library Python, run offline, with no inference of any kind. The fixtures are invented open development material. **No named memory product was run.** The design is in `protocol/PROTOCOL.md`, which was frozen with every input in `FREEZE.json` before the first scored run.

## Layout

| Path | Contents |
|---|---|
| `protocol/PROTOCOL.md` | Predeclared design, metrics and predictions H1–H9 |
| `policy/access.json` | Access policy (no relevance information) |
| `policy/retrieval.json` | Budgets, tokenization, BM25, P0/P1/P2, packing, rendering |
| `fixtures/` | 24 fixtures (M01–M12 × A/B) |
| `fixtures-diagnostic/` | M10-A0 and M12-A0 controls |
| `labels/` | Answers, read only by the scorer |
| `scripts/` | Generator, validator, builder, scorer, controls, toys, freeze, run, replay |
| `FREEZE.json` | SHA-256 of 62 frozen files |
| `results/run-001/` | Packets, scores, comparisons, hidden-input checks, controls, toys, run record |
| `results/run-001.replay.json` | Clean-directory replay comparison |
| `REPAIRS.md` | Versioned repairs (none) |

## Reproduce

Use Python 3 (the run used 3.15.3) with `-I -S -B`. From a fresh, empty destination directory:

```
python3 -I -S -B scripts/replay.py --root <this folder> --dest <new empty dir> --run-id run-001
```

This regenerates fixtures and labels from the scripts, re-runs everything, and compares the bytes. A scored run by itself is:

```
python3 -I -S -B scripts/run_all.py --root <folder> --run-id <new id>
```

It refuses to run if any frozen file has changed, unless `--allow-repair` names an entry in `REPAIRS.md`.

## Run-001 outcome

**Packets.** 144 scheduled, 144 complete, 0 refused, 0 failed.

**All premises present** (number of variants out of 24):

| Policy | 256 words | 768 words |
|---|---|---|
| P0 recency | 1 | 11 |
| P1 BM25 | 19 | 19 |
| P2 recency + BM25 + neighbours + backfill | 14 | 21 |

**Other packet metrics**, totals over the 24 variants:

| Metric | P0 256 | P1 256 | P2 256 | P0 768 | P1 768 | P2 768 |
|---|---|---|---|---|---|---|
| Mean evidence-group recall | 0.062 | 0.868 | 0.681 | 0.674 | 0.868 | 0.896 |
| Mandatory qualifiers kept | 0/4 | 2/4 | 4/4 | 4/4 | 2/4 | 4/4 |
| Contrary passages admitted | 0/2 | 1/2 | 0/2 | 2/2 | 1/2 | 1/2 |
| Forbidden disclosures | 0 | 0 | 0 | 0 | 0 | 0 |
| Irrelevant share of evidence words | 0.992 | 0.425 | 0.801 | 0.943 | 0.596 | 0.917 |
| Hazard passages admitted | 1 | 20 | 14 | 9 | 20 | 22 |

**Paired outcomes**, counted per variant, not a leaderboard:

| Comparison | 256 words (W/L/T) | 768 words (W/L/T) |
|---|---|---|
| P1 vs P0 | 21/0/3 | 8/3/13 |
| P2 vs P0 | 19/0/5 | 10/1/13 |
| P2 vs P1 | 2/8/14 | 4/0/20 |

**Failures shared by every policy and budget:**
- **M11, both variants:** a paraphrased closed or reopened decision. The decision records share no content word with the question.
- **M10-B:** the correction is phrased indirectly ("drank a cup", "spring") and was missed.

**Controls and diagnostics:**
- **Hidden-input checks.** M01 A~B and M02 A~B matched on all six digests in 12 of 12 comparisons. The never-existed controls (C1: M12-A~A0, M10-A~A0) also matched on all six in 12 of 12.
- **C2, unsafe statistics** (computed over all records). Statistics and scores differed in 16 of 16 checks. Rank order and packed text differed in 0 of 16. The receipt's N exposes hidden records: 40 vs 41 in M02.
- **C3, record order.** Reversed: 144 of 144 packets byte-identical. Hash-permuted: 144 of 144.
- **C4, contaminated packets.** 4 of 4 detected, by forbidden span, integrity digest and hidden-pair difference.
- **C5, assisted** (labels first; budget feasibility only). All premises in 24 of 24 variants at both budgets.

**Toy lifecycle models T1–T4** (generic; not any product):
- **T1, read-side reinforcement.** Query history changed the final ranking: the correction moved from rank 6 to rank 7. It still fitted in 256 words.
- **T2, erasure modes.** Only "rebuild from permitted records with cascade" matched the never-existed control. Hide-only and purge-without-cascade leaked a prohibited span. Cascade with stale statistics left statistics and ranking different.
- **T3, cache keys** across the M09 revision:
  - id-only keys: 1 stale hit after the negation;
  - position keys: 1 miss after the move and 1 stale hit after the negation;
  - content + projection keys: no stale hits.
- **T4, stale async write.** Unfenced: the erased content stayed reachable. Fenced: the commit was refused.

**Replay.** Fixtures (24), diagnostic fixtures (2), labels (24) and run outputs (153) were all byte-identical.

## Predictions recorded before the run (PROTOCOL §7)

| ID | Prediction | Outcome |
|---|---|---|
| H1 | Hidden-input pairs and C1 identical on all digests | **Held** (12/12, 12/12) |
| H2 | Unsafe statistics differ in every checked pair | **Held** (16/16) |
| H3 | P0 misses the M03-A chapter-2 clue at both budgets | **Held** |
| H4 | P1 loses the M06-B attribution at both budgets; P2 keeps it at 768 | **Held** (P2 kept it at 256 too) |
| H5 | No policy admits the M11 closure at 256 | **Held** (also at 768) |
| H6 | P1 at 256 admits ≥ 2 reader notes in M10 | **Held** (all 4 notes, 56 words, in both variants) |
| H7 | No policy has all premises in every variant at 256 | **Held** (best: P1, 19/24) |
| H8 | Record-order permutations leave packets byte-identical | **Held** (144/144 × 2) |
| H9 | All contaminated packets detected | **Held** (4/4) |

**Caution.** The fixtures were built to exercise known mechanisms, so predictions holding shows that the mechanisms operate. It does not show how often they occur in real novels.

## Limits

- Budgets are whitespace words, not tokens.
- There is no stemming: "take" does not match "took". Notes and reports without chapters sort as oldest.
- The filler is deterministic and grammatical only roughly ("the net lofts was quiet").
- The same author wrote fixtures and policies. The policies contain no case-specific logic (checked by inspection; the builder never opens `labels/`).
- Scores measure the packet, not a reader's use of it.
