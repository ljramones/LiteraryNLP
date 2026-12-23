# 06 — Future experiments (design only; nothing here was run)

None of this is authorized yet. Each experiment needs **fresh authorization**, and **nothing is charged to the LIT-003 budget**, which stays at 54 requests for its own purposes. Request counts below are exact for the design as written.

## Q1 — Do real engines behave as their source suggests?

**Question.** Under the strict configuration in `01-Spector.md` §12, does Spector produce scoped, side-effect-free, replayable and erasure-clean rankings? How does it compare with the R03 JDK BM25 policy and with a Lucene per-projection adapter? At most one further alternative may be added, and only if Q1 changes the decision.

**Environment:**
- A disposable machine or VM with no shared caches, model servers, repositories or credentials.
- JDK 25 obtained by the operator through normal channels.
- Spector built from source at tag `v0.1.0-beta.1` (`23e04d9e`) **and** at `main` `f361e7c6`, because the traced erasure fixes are unreleased.
- No NPX launcher. Telemetry off. **Zero LLM or embedding requests:** `KEYWORD_ONLY` throughout.
- An optional second phase with a pinned local embedder needs separate approval.

**Inputs.** The R03 fixtures M01, M02, M10 and M12, including the diagnostic A0 variants. Use the frozen `policy/access.json` to produce the permitted record set for each projection. Each engine receives only those records, plus the deliberately unscoped variant where noted.

| Step | Action | Pass condition |
|---|---|---|
| 0 | `javap -v` on Spector classes that use `StructuredTaskScope` and the Vector API | Records whether they are preview class files (minor version 65535). Informational: it sets the deployment constraint. |
| 1 | Ingest each permitted set into (a) a separate runtime per projection and (b) two namespaces via `attach`, in both attach orders | Ordered ids **and scores** identical between (a) and both (b) orders |
| 2 | Same query 3× in OBSERVE + SIMILARITY; then 3× in the defaults (LEARN + COGNITIVE) | Strict mode gives identical results across all repeats. Defaults: record the drift, which is expected. |
| 3 | Restart the process; repeat step 2's strict query | Identical to before the restart |
| 4 | M12: `forget` `m12-an1` (default FLAG), query; then `purge` with TOMBSTONE cascade, query | After purge, ids and scores equal the M12-A0 never-existed control. Record the state after forget only. |
| 5 | M01/M02: a single store holding all records, queried with filters (unscoped) vs per-projection stores | Per-projection results equal the R03 P1 ranking on the same ids. Record any score drift in the unscoped store. |
| 6 | Lucene adapter: one index per projection digest, BM25 k1 1.2, b 0.75, analyzer matching R03 tokenization as closely as Lucene allows | Rank order equals R03 P1 for all four fixtures. Score differences are explained by the analyzer. |

**Request counts.**
- LLM: 0.
- Embedding: 0.
- Engine queries, all local and free:
  - Steps 1–2: 4 fixtures × 3 configurations (separate runtime, attach order AB, attach order BA) × 2 namespaces × 6 queries (3 strict + 3 default) = 144.
  - Step 3 (restart): 4 × 3 = 12.
  - Step 4 (erasure, M12 only): 2 × 3 = 6.
  - Step 5 (unscoped vs per-projection, M01 and M02): 2 × 2 × 3 = 12.
  - Step 6 (Lucene): 4.
  - **Total: 178 local engine queries.**

**Decision rule.** Any failure in steps 1–4 keeps Spector out of every role. Passing all of them makes it eligible only for a bounded trial as a disposable accelerator, and only if the JDK policy proves too slow or too weak on the blind set. R03 did not measure speed.

**Time cap.** One working day, including the build. Stop at the first step-0 or step-1 failure.

## Q2 — Does a memory policy make the reader better?

**Question.** For local readers, does a receipted evidence supplement improve evidence-cited answers over prose alone? Is any gain larger than ordinary repeat variation, as LIT-003 itself requires?

Any claim that a smaller model with memory beats a larger model without it remains a **hypothesis** until it is tested here.

**Blindness.** R03 fixtures are open development material and must **not** be the test set. Build a fresh blind set with the same generator design: 12 new pairs, the same mechanisms, new invented scenes. Someone other than the policy author should write it, and the labels must be sealed before any packet is built.

**Arms.** Each item is a first-reading or author question with a fixed 4,096-token input cap and a 512-token output cap. Counts are exact, using `ExactBudget` and BurrToken parity, or the native tokenizer.

| Arm | Input |
|---|---|
| A | Recent prose window only (sequential baseline; fills the prose allocation) |
| B | A + P2 supplement packet (≤ 700 tokens) with receipt: the LIT-003 "S1 hybrid" shape |
| C | P2 packet only (no prose window) |
| D | A + P1 supplement packet (pure BM25) |
| E | A + decisions section (ledger lookup by topic; author items only; same as A on others) |
| F | Question + current text only (floor) |
| Oracle control | A + assisted packet: labels supply the required evidence, then P2. This is the upper bound, reported separately and never pooled. |

**Scoring.** No live judge, so there is zero judging inference. Each answer must:
- pick from a fixed option set: yes / no / cannot tell yet / different people / one source / several sources;
- cite passage ids.

The deterministic scorer then checks three things:
- **Correctness:** the chosen option against the sealed labels.
- **Citation validity:** cited ids that are in the packet and in the required groups.
- **Forbidden content:** the answer must not use hidden or erased spans.

The primary outcome is correct **and** validly cited. Abstention items count as correct only with "cannot tell yet" plus a citation of what is missing.

**Request count:**
- 24 items × 7 arms (A–F + oracle) × 2 local reader models = 336 requests.
- Plus a repeat of arms A and B (24 × 2 × 2) = 96 requests, to measure repeat variation.
- **Total 432 requests.** Maximum input 432 × 4,096 = 1,769,472 tokens. Maximum output 432 × 512 = 221,184 tokens.
- Local models only, with zero external spend.
- If authorization caps requests lower, drop arm D first, then C. Never drop the repeat or the oracle.

**Analysis.** Paired per item, B vs A as primary. Report:
- win/loss/tie;
- the exact sign test;
- the A-vs-A repeat disagreement rate.

If B−A is within the A-vs-A repeat band, say so. Oracle − A bounds what any selection policy could add. If the oracle does not beat A, memory is not the bottleneck, and the next investment is the reader, not memory.

**What would reverse the R03 recommendation:**
- B ≤ A, while oracle > A, would mean P2 selection is the problem. Revisit the policy, perhaps P1 with an attribution rule. Still no engine.
- Under Q1, a passed Spector or Lucene run whose packets beat P2 on the blind set at equal tokens would make that engine the accelerator.
- A ≈ B ≈ oracle would mean no extra memory is needed yet: keep the prose window and the journal.

## LIT-003 amendment (justified, costless; L05)

**Proposal.** Specify the slot 13–14 "S1 hybrid" supplement as R03's frozen deterministic policy:
- P2 order;
- statistics from the permitted cutoff only;
- BurrToken `EvidencePackets` prefix packing;
- a final `ExactBudget` count;
- a retrieval receipt stored with the run.

**What this changes.** It uses **no additional calls, tokens or slots**. It only fixes what "scoped deterministic evidence" means, so the hybrid result can be attributed to a declared policy and replayed.

**Also report:**
- the receipt's unadmitted-words count;
- the hybrid-vs-repeat comparison LIT-003 already requires.
