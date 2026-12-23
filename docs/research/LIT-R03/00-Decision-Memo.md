# LIT-R03 decision memo

**Decision.** Do not adopt Spector or any cognitive memory engine now. Instead, add a small, deterministic, JDK-only retrieval policy that applies scope before statistics, is rebuilt per projection, and emits a receipt for every packet. Use it only to supplement sequential reading. Author decisions come from LiteraryNLP's existing ledger by topic key, never from similarity search.

**Strongest alternative.** An Apache Lucene index built per projection digest, with LiteraryNLP's records still authoritative. It becomes the choice if the JDK policy proves too slow or too weak on a blind test.

## The two questions

**1. Can a memory policy put better evidence into a fixed budget?** Yes, on R03's invented fixtures (R03 run). All 144 scheduled packets completed; none were refused or failed.

| Policy | All premises, 256 words | All premises, 768 words |
|---|---|---|
| Recency (P0) | 1 of 24 | 11 of 24 |
| BM25 (P1) | 19 of 24 | 19 of 24 |
| BM25 + neighbours + backfill (P2) | 14 of 24 | 21 of 24 |

- **Qualifiers:** P2 kept all 4 mandatory qualifiers. P1 kept 2: it dropped M06-B's reported-speech attribution.
- **Noise:** 80–92% of P2's evidence words were irrelevant, against 43–60% for P1.
- **No policy dominates.**
- **Shared failures:** every policy missed a paraphrased author decision (M11) and an indirectly worded correction (M10-B).

**2. Does the reader use it better?** Unknown. This is designed as Q2 in `06-Future-Experiments.md`, not run.

## Do we need a cognitive memory engine?

Not yet.
- **Raw history beats explicit memory.** A controlled 2026 comparison (P20) found that explicit memory systems gave "no consistent advantage" over raw-history retrieval.
- **Long context is not enough.** NoCha, NoLiMa and the long-context RAG study (P11) show that large windows and literal retrieval do not ensure use.
- **Selection is the bottleneck.** Oracle packets fit all required evidence into 256 words for all 24 variants (R03 run). The limit is choosing evidence, not storing it.
- **Spector conflicts with novel-reading needs** (source trace): reads mutate state by default (LEARN); `attach` shares recall state; same-ID rewrites are ignored; contradictions resolve newest-wins; BM25 statistics ignore projections; purge has no derived cascade; erasure fixes are unreleased; JDK 25 preview flags are required.

**Spector verdicts:**
- **Disposable accelerator:** not now; possible only after a passed runtime test.
- **Per-reading working memory:** no.
- **Author collaboration memory:** no, for now.
- **Authoritative evidence storage:** never.

## Best evidence

**For:**
- Scope-first statistics kept first-reading packets unaffected by later chapters, private notes and erased records. Hidden-input pairs and never-existed controls matched on all six digests in 24 of 24 comparisons.
- 0 of 144 packets leaked forbidden content.
- Clean replay reproduced 203 files byte for byte.
- Record-order permutations changed nothing (144 of 144, twice).

**Against:**
- Lexical policies miss paraphrase and oblique links.
- P2's noise may hurt readers.
- R03 measured packets, not reading.
- One author wrote both the fixtures and the policies.
- Budgets were in words, not tokens.

## Leakage and replay

- **Forbidden disclosures:** 0.
- **Contaminated-packet negative control:** detected 4 of 4.
- **Unsafe-statistics diagnostic.** Computing statistics over all records changed statistics and scores in 16 of 16 checks, but not the packed text. The receipt's record count alone (40 vs 41) revealed a private note, so receipts must come from the projection only.
- **Replay:** byte-identical.

## What would reverse this

- **The supplement adds nothing but oracle evidence helps** (B ≤ A < oracle): selection is wrong, so revise the policy. Still no engine.
- **An engine passes Q1 and beats P2 at equal tokens on a blind set:** adopt it as the accelerator.
- **Nothing helps** (A ≈ B ≈ oracle): add no infrastructure.

## Next steps

**Largest unknown.** Whether local readers use correct, receipted evidence better than prose alone, and whether P2's noise cancels its recall.

**Smallest useful next test.** A reduced Q2 on a fresh, blind 24-item set:
- arms: A (prose), B (prose + P2) and oracle;
- two local models;
- one repeat of A.

That is 24 × 3 × 2 + 24 × 2 = **192 local requests**, scored deterministically. Spend is zero, but it needs fresh authorization outside LIT-003.

**LIT-003 amendment** (no extra calls, tokens or slots). Define the "S1 hybrid" in slots 13–14 as R03's frozen P2:
- statistics from the permitted cutoff only;
- BurrToken prefix packing;
- a final `ExactBudget` count;
- a stored receipt.

## Accounting

Inspected, not run: Spector, Graphiti, Hindsight, Mem0, Letta, Lucene. Run: self-authored standard-library scripts only. Live inference, spend and LIT-003 use: zero. A verified copy sits uncommitted in LiteraryNLP `docs/research/LIT-R03/`, at the user's request.
