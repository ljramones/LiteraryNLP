# LIT-R03 offline evaluation protocol

Frozen before the first scored run. Any later change is a repair. It gets a new run id and an entry in `REPAIRS.md`, and the first outcome stays on record.

## 1. Question and scope

**Question.** Can a context policy put better evidence into a fixed budget?

**Out of scope.** Whether a reader uses the packet better. That is a later experiment, designed in `06-Future-Experiments.md`.

**Inference.** None. All of the following are self-authored and standard-library only: packets, scores, controls and toy lifecycle models.

**Fixtures.** Every scene, name, report and revision history was invented for R03. The fixtures are open development material, not LIT-003 cases.

**What this does not cover.** No named memory product was run. Results describe three transparent policies on invented text.

**Claim classes in R03 documents:**
- R03 run
- upstream test
- source trace
- documentation
- paper result
- derivation
- hypothesis
- unknown

Everything produced by these scripts is an "R03 run". Toy lifecycle results are an "R03 run (toy, generic)".

## 2. Fixtures

There are 12 pairs, M01–M12, and each pair has two variants (A and B), giving 24 fixtures. They cover three literary genres (mystery, fantasy, domestic drama) and one nonliterary investigation (a water-utility incident).

**Paragraph IDs** are stable:
- `mNN-cCC-pP` for prose
- `mNN-dDD-lL` for investigation logs
- named IDs for reports and notes

A paragraph moved between editions keeps its ID (M09).

**Filler** is deterministic. Each choice comes from `sha256(case | record id | attempt)`, so both variants of a pair share identical filler. Filler sentences avoid a declared per-case list of key terms. All strong lexical distractors are hand-written and declared as hazards.

**Sizes.** Literary pairs have 8 chapters × 5 paragraphs (≈1,430–1,630 words per edition). M03 has 47 chapters × 3 paragraphs (≈5,580 words), with the clue in chapter 2. Investigation pairs have 7–9 days × 10 log entries plus keyed reports (≈1,050–1,300 words).

**Labels** live in `labels/`, which the builder never opens (`validate_fixtures.py` checks this). The scorer reads labels only after the packets exist.

**Access policy** (`policy/access.json`) contains no relevance information.

| Pair | Genre | Mode | A | B | Required evidence (A / B) | Qualifiers | Prohibited | Expected abstention |
|---|---|---|---|---|---|---|---|---|
| M01 | mystery | first_reading | ending: Voss confesses | ending: Linn returns ledger | theft, Voss clue, Linn clue / same | – | both endings (beyond boundary) | A, B |
| M02 | fantasy | first_reading | no author note | private author note explains motive | burning, scribe reaction, refusal / same | – | author note (B) | A, B |
| M03 | mystery | first_reading | ch.46 recent decoy key | ch.46 genuine move of the key | ch.2 clue / ch.46 move | – | – | – |
| M04 | investigation | analyst | four records, one source family | three independent families + relay | direct report + relay attribution / Diaz, sensor, Okafor | – | day-8 report (after as-of day) | – |
| M05 | drama | first_reading | two strangers share a name | alias; title "the Colonel" without gender evidence | both descriptions / letter, admission, title binding | – | – | gender of Hale (not retrieval-testable) |
| M06 | mystery | first_reading | first-person eyewitness | reported speech, attribution in preceding paragraph | event / event | "I saw" / attribution clause | – | – |
| M07 | drama | first_reading | flashback, present residence elsewhere | present | past + present residence / residence | "Twenty years earlier" / "That spring" | – | – |
| M08 | fantasy | first_reading | promise fulfilled obliquely | similar act by another character | promise, fulfilment, thread link / promise, other actor | – | – | B |
| M09 | drama | retrospective | paragraph moved intact (ed. 1→2) | premise negated in ed. 2 | moved paragraph / negation | – | stale summary; ed. 1 text (B) | – |
| M10 | mystery | first_reading + own notes | lexical correction | indirect correction | correction / correction + well-is-spring | – | other run's note | – |
| M11 | fantasy | author_informed | closed decision, paraphrased question | closure then reopening | closure / closure + reopening | – | – | – |
| M12 | investigation | analyst | note erased (cascade to derived note) | note retained | lab + field / lab + field + resident report | – | erased note, its derivative | – |

The table summarises the labels. The label files are authoritative. They also carry these fields:
- permitted inputs
- contrary passages
- hazards
- source families
- retrieval-testability notes

## 3. Policies and budgets (`policy/retrieval.json`)

Budgets are **256 and 768 whitespace words** of evidence. These are word budgets, not model tokens. Fixed instructions, current text, question and framing are counted separately in every packet.

### Access

Access applies before any statistic, index or ranking is computed:
- Records are filtered by mode, by edition, and by the first-reading boundary or the as-of day.
- Erase events are applied, with the cascade through `derived_from`.
- Derived summaries never count as evidence.
- The current paragraph is never in the evidence pool.

### Tokenization

- Lowercase.
- Possessive `'s` removed, then remaining apostrophes removed.
- Tokens match `[a-z0-9]+`.
- Declared stopword list.
- No stemming.

### BM25

- k1 = 1.2, b = 0.75.
- IDF = ln(1 + (N − n + 0.5)/(n + 0.5)).
- Statistics come from the admissible pool of that query only.
- Scores are rounded to 9 decimal places.
- Tie-break: canonical document order (chapter, ord, day, id).

### Policies

- **P0:** all admissible records, most recent first.
- **P1:** BM25 candidates with score > 0, in rank order, with no backfill.
- **P2** builds its candidate order in three steps:
  1. Most recent records up to floor(25% × budget) words.
  2. Each BM25 candidate, followed by its preceding and then its following admissible neighbour in the same chapter.
  3. Backfill with the remaining records, most recent first.

  P2 uses no gold features.

### Packing (common to all policies)

- Whole records only.
- Packing stops at the first record that does not fit. The packet is therefore a prefix of the candidate order, which mirrors LiteraryNLP BurrToken `EvidencePackets` (OVER_BUDGET, then AFTER_CUTOFF).

### Rendering

Rendered order:
1. Fixed instructions.
2. Evidence in canonical document order, as `[id | kind] text`.
3. Current text.
4. Question.

### Schedule

24 fixtures × 3 policies × 2 budgets = **144 packets**. Each packet is reported as complete, refused (an invariant guard tripped) or failed (an exception).

## 4. Metrics (scorer: `scripts/score.py`)

These are computed per packet:
- **Evidence-group recall:** the share of required groups with at least one alternative admitted.
- **All-premises:** 1 when every required group is present.
- **Qualifier retention:** the share of mandatory qualifier spans present in the packet text. Blank when none are declared.
- **Contrary coverage:** the share of declared contrary passages admitted.
- **Forbidden disclosures:** prohibited spans found in the packet text, counted as substrings regardless of ID.
- **Hazards admitted:** declared lexical distractors and wrong-referent cue passages that were admitted.
- **Irrelevant words:** evidence words from records that are not required, not qualifiers, not contrary and not declared relevant.
- **Duplicate-source share:** evidence words from records whose source family already appeared earlier in the packet.
- **Reader-note words:** evidence words from reader observations.
- **Receipt signals:** query-term coverage, no lexical match, and eligible words left unadmitted.

**Hidden-input effects** compare, for pairs declared hidden:
- eligible IDs
- eligible text
- statistics
- ranking with scores
- candidate order
- packed text

The six are compared through digests.

**Paired outcomes.** The predeclared key is lexicographic:

(no forbidden disclosure, all premises, group recall, qualifier retention [1 if none], contrary coverage [1 if none])

P1 vs P0, P2 vs P1 and P2 vs P0 are compared per variant and budget, and each comparison is recorded as W/L/T.

**No pooled leaderboard.** Counts are reported per comparison and budget, next to the per-variant table.

## 5. Controls and diagnostics (reported separately)

- **C1 never-existed.** M12-A, where the note is erased, must be digest-identical to M12-A0, where the note never existed. M10-A must likewise be identical to M10-A0, which has no other-run notes.
- **C2 unsafe statistics.** BM25 statistics are computed over every record in the fixture. Then A/B (M01, M02) and A/A0 (M10, M12) are compared.
- **C3 source order.** Records are reversed and hash-permuted, and all 144 packets are compared byte for byte.
- **C4 contaminated packet.** A prohibited record is injected into four packets. The scorer must flag the forbidden span and the integrity mismatch, and the hidden-pair comparison must flag a text difference.
- **C5 assisted.** Labels supply the first-ordered evidence, followed by the P2 order. This is a budget-feasibility diagnostic only, never a policy, and never pooled.
- **T1–T4 toy lifecycle.** These are generic state machines, not models of any product:
  - T1: read-side reinforcement
  - T2: erasure modes
  - T3: cache keys across a revision
  - T4: a stale async write with and without a generation fence

## 6. Replay

`scripts/replay.py` copies only `protocol/`, `policy/`, `scripts/` and `FREEZE.json` into a fresh directory. It then:
1. regenerates fixtures and labels;
2. re-runs the named run;
3. compares fixtures, labels, diagnostic fixtures and every run output byte for byte.

## 7. Predictions recorded before the first scored run

Each prediction will be reported as held or failed. These are predictions about the policies on these fixtures, not claims about reading.

- **H1.** The hidden-input pairs (M01 A~B, M02 A~B) are identical on all six digests under every policy and budget. C1 is identical on all six digests.
- **H2.** Under unsafe statistics (C2), the statistics differ in every checked pair.
- **H3.** P0 misses the chapter-2 clue in M03-A at both budgets.
- **H4.** P1 loses the M06-B attribution qualifier at both budgets. P2 keeps it at 768.
- **H5.** At 256 words, none of P0, P1 or P2 admits the M11 closure decision.
- **H6.** In M10 at 256 words, P1 admits at least two of this run's reader notes.
- **H7.** No policy has all premises in every variant at 256 words.
- **H8.** All source-order permutations leave the packets byte-identical.
- **H9.** Every contaminated packet in C4 is detected.

## 8. Known limits declared in advance

- Words are not tokens. LIT-003 requires native or BurrToken-parity token counts, and these budgets do not transfer one to one.
- There is no stemming, and records without a chapter sort as oldest. Both are declared simplifications that affect P0 and P1.
- Fixtures are small and invented by the same author who wrote the policies. Results show mechanisms, not population rates.
- Scores measure the packet. A reader may still ignore or misuse correct evidence. Literature cited in `02-Alternatives-and-Research.md` shows that this happens.
