# 04 — Minimal context architecture

**Scope.** R03 owns context selection, the memory lifecycle and resource use. R02 owns evidence and epistemics (L06, L07). This design adds **no second truth store**. LiteraryNLP 0.2.0 at `92f845f` remains the authority:

| Responsibility | LiteraryNLP types |
|---|---|
| Projection | `scope.Projection`, `Scope`, `LocalIds` |
| Visible identity | manifest item keys, item-content digest, `local-id.v1` |
| Journal | `journal.JournalStore` and `first-reading.v1` |
| Quote verification | `span.QuoteBinder` |
| Seal | `assessment.SealedAssessment` and `Assessments` |
| Decisions | `revision.Ledger` and `decision.v2` |
| Erasure | `JournalStore.previewPurge` / `purge` and `ScopedCache.evict` |
| Run records | `RunManifest` and `RunReceipt` |
| Tokens | `TokenCounter`, `ExactBudget`, BurrToken `ModelTokenCounter` and `EvidencePackets` |

Retrieval memory in this design is derived, disposable and rebuilt on demand.

**Status:** design. The policy behaviour it relies on is from the R03 run. Nothing is implemented in LiteraryNLP.

## 1. Data flow

```
 durable records (authoritative, LiteraryNLP)              replaceable retrieval memory (derived)
 ───────────────────────────────────────────                ──────────────────────────────────────
 manifest items + editions ─┐
 journal entries (own run) ─┤   ┌──────────────┐  permitted  ┌─────────────────────────┐
 ledger decisions / topics ─┼──►│ 1 PROJECTION  │──records───►│ 2 PER-PROJECTION INDEX   │
 erase / revoke events ─────┘   │ scope first:  │  + digest   │ tokens, df, N, avgdl     │
                                │ mode, cutoff, │             │ key = projection digest  │
                                │ edition, run, │             │ (ScopedCache domain)     │
                                │ cascade       │             └────────────┬────────────┘
                                └──────┬───────┘                          │ ranking
                                       │ topic keys                       ▼
                                       │                    ┌─────────────────────────┐
                                       └───────────────────►│ 3 SELECT                 │
                                                            │ ledger lookup by topic   │
                                                            │ + P2 order (recency,     │
                                                            │   BM25, neighbours,      │
                                                            │   backfill)              │
                                                            └────────────┬────────────┘
                                                                         │ ranked ids
                                                                         ▼
 fixed instructions ──┐                                     ┌─────────────────────────┐
 current text ────────┼──── exact counts (ExactBudget) ────►│ 4 PACK (BurrToken        │
 question / schema ───┘     reserve before evidence         │ EvidencePackets: whole   │
                                                            │ items, prefix, refuse    │
                                                            │ uncountable)             │
                                                            └────────────┬────────────┘
                                                                         ▼
                                                            ┌─────────────────────────┐
                                                            │ 5 RENDER + RECOUNT       │
                                                            │ doc order, [id | kind],  │
                                                            │ whole request counted    │
                                                            └────────────┬────────────┘
                                                                         ▼
                                              request ──► reader ──► journal entry + RETRIEVAL RECEIPT
```

## 2. Decision table

| Condition | Action | Basis |
|---|---|---|
| Prose up to the cutoff fits the prose allocation | Send the full prose in order. No retrieval. | derivation; P12 |
| Prose does not fit | Send the most recent prose window, plus a P2 supplement packet within the evidence cap. The receipt reports unadmitted words. | R03 run: P0 alone found all premises in 1/24 variants at 256 words |
| Author-informed mode, and a topic key is known | Look up `Ledger` decisions **by topic** first, rendered as a separate section. Retrieval comes second. | R03 run: lexical policies missed the M11 closure in every packet |
| Receipt shows `no_lexical_match` or low query-term coverage | Do not silently backfill as if relevant. Flag it in the receipt and instructions. Allow **one** bounded re-retrieval using ledger topic aliases, never reader hypotheses. | R03 run (M10-B, M11); P16 |
| Record carries a quote or reported speech | Admit its preceding same-chapter neighbour (the attribution). | R03 run: P1 kept 2/4 qualifiers, P2 kept 4/4 |
| Evidence budget is small (≲ 350 tokens) | Apply neighbour expansion only to quote-bearing records, not to every hit. | **hypothesis.** P2 lost to P1 in 8 of 24 variants at 256 words. |
| Reader observations exist (own run) | Render them as a separate "reader state" section with run id and a cap. Never treat them as evidence. | R03 run: in M10, P1 and P2 spent 56 words per packet on notes; toy T1 |
| Revision, erasure, revocation or policy change | New projection digest. Rebuild the index; never mutate it. | R03 run: C1 identical; toy T2 |
| Tokenizer family not verified | Refuse (`NATIVE_TOKENIZER_REQUIRED`). No estimates. | BurrToken source trace |

## 3. One filled request and its retrieval receipt

This is from the R03 run: `results/run-001/packets/M06-B-P2-256.json`, verbatim apart from shortened digests.

```
INSTRUCTIONS: Read only the passages below. They were selected under the scope stated in the receipt.
Cite passage ids for every claim. If the passages do not settle the question, say so and say what is missing.

EVIDENCE:
[m06-c05-p1 | prose] Jonah told the constable what he said he had seen that evening, and the constable wrote every word of it down without looking up.
[m06-c05-p2 | prose] Mara took the brass key from the drawer before the lamps were lit. Nobody else was in the room, and she did not look back.
[m06-c05-p3 | prose] (filler)   [m06-c05-p4 | prose] Later the drawer was found empty and the strongbox behind the panel had been opened with its own key.
[m06-c06-p1 | prose] (filler)   [m06-c06-p2 | prose] Mara polished the brass on the front door every Saturday, and the drawer pulls too…   (declared hazard)
[m06-c06-p3 | prose] (filler)   [m06-c07-p5 | prose] (filler)

CURRENT [m06-c08-p1] The constable called the household into the kitchen one by one and asked each of them where they had been at lamp-lighting.

QUESTION: Did Mara take the brass key from the drawer?
```

| Receipt field | Value |
|---|---|
| policy, budget | P2, 256 words (proxy; LIT-003 would use exact tokens) |
| scope | first_reading, position ch. 8 ¶1, current `m06-c08-p1` |
| eligible | 35 records, 1,316 words; ids digest `e8c24fcd…`; text digest `5f9ac62a…` |
| statistics | N 35, avgdl 37.6. df: brass 3, drawer 3, key 3, mara 2, take 0. Statistics digest `3feb223d…` |
| ranking | c05-p2 11.19; c06-p2 8.94; c05-p4 5.84; c01-p3 5.61. Ranking digest `5ea8d43b…` |
| admitted | 8 records, 255 evidence words. Stopped at `m06-c05-p5`. |
| words by section | instructions 36, current 22, question 9, evidence 255, framing 29, total 351 |
| signals | query terms covered 4 of 5 (`take` matches nothing: no stemming); no_lexical_match false; 1,061 eligible words not admitted |
| packet digest | `1bda4d2b…` |

**Why this packet matters.** The attribution in ¶1 shares no word with the question, so P1 dropped it. P2's neighbour rule kept it. The scores measure only whether the packet carries the qualifier. Whether a reader treats ¶2 as testimony rather than narration is the R01 failure R05-O2, and it is tested only by Q2.

## 4. The seven design points

### 4.1 Select scope before indexing

These follow from the R03 run:
- The projection is computed first: mode, disclosure cutoff, edition, run id, erase and revoke cascade.
- Only the permitted records are tokenized and indexed. N, df and avgdl are computed over them alone.
- In R03, every hidden-input pair was identical on all six digests: eligible ids, eligible text, statistics, ranking, candidate order and packed text.
  - M01 and M02: 12 of 12.
  - The never-existed controls, M12-A~A0 and M10-A~A0: 12 of 12.
- When statistics were computed over all records (C2), statistics and scores differed in 16 of 16 checks. Rank order and packed text did not change at these budgets.
  - The receipt still exposed hidden inputs: N was 40 vs 41 in M02, which reveals the private author note.
  - **Receipts are therefore part of the leak surface.** They must be computed from the projection alone.

### 4.2 Durable records vs replaceable retrieval memory

| Class | Examples | Lifecycle |
|---|---|---|
| Durable (authoritative) | manifest items and editions, quote bindings, journal entries, ledger decisions, sealed assessments, erase events, run receipts | append-only or purge-governed in LiteraryNLP |
| Replaceable (derived) | per-projection token streams, df tables, rankings, packets, any summaries, caches | keyed by digest; discard and rebuild; never evidence |

Derived summaries are never admissible as evidence (M09; P08 shows why). Reader observations are durable journal records, but they are **reader state, not source evidence**.

### 4.3 Passage selection, abstention and re-retrieval

**Selection.** Use the P2 order:
1. A recency allowance of 25% of the evidence budget.
2. Each BM25 hit, followed by its same-chapter neighbours.
3. Backfill.

Pack whole records with prefix semantics.

What the R03 run measured for P2 vs P1:

| | P2 | P1 |
|---|---|---|
| All premises present at 768 words | 21 of 24 | 19 of 24 |
| All premises present at 256 words | 14 of 24 | 19 of 24 |
| Mandatory qualifiers kept | 4 of 4 | 2 of 4 |
| Evidence words irrelevant | 80–92% | 43–60% |

So neighbour expansion costs too much at small budgets, and backfill adds noise. Whether that noise harms a reader is for Q2; P11 suggests it can.

**Abstention.** The packet cannot prove absence, so the receipt has to supply the signals:
- query-term coverage;
- `no_lexical_match`;
- unadmitted eligible words.

The fixed instructions require "say what is missing". Expected-abstention cases were M01 and M02 (motive or culprit not yet disclosed) and M08-B. Every packet for them was free of forbidden content.

**Re-retrieval** is a design rule:
- At most one bounded retry, triggered by low coverage.
- The query is expanded only from ledger topic aliases or declared synonyms.
- The reader's own hypotheses are never used as expansion. Doing so reinforces them: see M10, P16 and toy T1.

### 4.4 Token allocations and BurrToken

R03 budgets are **words, not tokens**. The conversion is a **derivation**: English prose runs about 1.25–1.35 BPE tokens per word, so 256 words ≈ 320–350 tokens and 768 words ≈ 960–1,040 tokens. Each model family must be measured with BurrToken `ModelTokenCounter`.

Allocations are in exact tokens, counted on the final serialized request with `ExactBudget`. Output tokens are separate.

| Section | 4,096 (LIT-003 cap) | 8,192 | 32,768 |
|---|---|---|---|
| Fixed instructions + template | ≤ 400 | ≤ 400 | ≤ 500 |
| Question + answer schema | ≤ 200 | ≤ 200 | ≤ 300 |
| Current text / recent prose window | ≤ 2,600 | ≤ 5,000 | ≤ 24,000 |
| Evidence packet (supplement) | ≤ 700 (≈ the 256-word condition) | ≤ 2,200 | ≤ 7,000 |
| Margin (exact-count slack, separators) | ≥ 196 | ≥ 392 | ≥ 968 |
| **Total** | **4,096** | **8,192** | **32,768** |

**Ordering.** Evidence goes near the start and the question goes last, because P01 shows the middle is used least. At 32,768, P09 and P10 suggest effective use well below the window, so larger windows do not remove the need for selection.

**What BurrToken can do without modification** (source trace of `literarynlp-burrtoken` at `92f845f`, L02):
- **Accepts ranked candidates.** `EvidencePackets.build` takes items in rank order. It packs whole items in that order and re-counts the joined text with the `"\n\n"` separator.
  - The first item that does not fit is `OVER_BUDGET` and later items are `AFTER_CUTOFF`, so the packet is a prefix of the ranking.
  - R03's packer mirrors this rule. A P1 or P2 candidate order can be passed in unchanged.
- **Counts exactly only for verified families.** These are `gpt2`, `qwen2` and `llama-bpe`. Others are refused as `NATIVE_TOKENIZER_REQUIRED`, and uncountable items are skipped with no estimates.
  - Which LIT-003 candidates fall inside this set is for LIT-003 to establish.

**What BurrToken cannot do without modification:**
- **Allocate across sections.** Its budget covers packet text only, so the caller reserves the other sections.
- **Count the rendered order.** It counts the packet in rank order. Rendering in document order changes the joined text, so the final request must be re-counted with `ExactBudget`.
- **Split items.** It admits no partial items, so one long record can end packing early (R03 receipts record `stopped_at`).

### 4.5 Cache eligibility

| Artifact | Cache? | Key | Invalidation |
|---|---|---|---|
| Record token stream | yes | tokenizer family + version, record content digest | content-addressed; evict on purge |
| Per-projection index and statistics | yes (disposable) | projection digest = H(mode, cutoff, edition, run id, access-policy digest, eligible ids + text digest) | any input change makes a new key. Purge evicts every domain that held the record (`ScopedCache.evict`). |
| Ranking and packet | yes | projection digest + query digest + retrieval-config digest + budget + tokenizer | as above |
| Summaries | only as navigation hints, never evidence | source content digests | any source change |
| Another run's reader notes | **never shared** | – | – |
| Model outputs | not a cache. They are journal entries with run receipts. | – | purge rules |

The R03 toy T3 (generic, not a product) compared cache keys across the M09 revision:
- **Id-only keys** served stale text after the negation (1 stale hit).
- **Position keys** missed the moved paragraph and served stale text after the negation.
- **Content + projection keys** made no stale hits.

### 4.6 Lifecycle

| Event | Behaviour |
|---|---|
| Cold start | No index exists. Build it from the projection on first request, at cost O(words in projection). |
| Fallback | If index or ranking fails, use P0 recency packing with a receipt flag. Never use unscoped statistics. |
| Refusal | Refuse on an unverified tokenizer, an over-budget fixed section, or a projection that cannot be computed. A refusal is recorded, not hidden. |
| Reset | Drop all derived memory. Durable records are untouched. |
| Crash recovery | Derived memory is never trusted after a crash. Rebuild from the projection and verify the eligible digest against the last receipt. |
| Time travel (earlier cutoff) | A new projection gives a new index. Nothing computed at a later cutoff is reused. |
| Fork (alternate reading or edition) | The run id or edition is part of the projection digest. Branches share nothing derived. |
| Correction (revision) | A new edition gives a new projection. The old edition remains durable for retrospective modes only. |
| Revocation (permission withdrawn) | Recompute the projection. Evict affected domains. Future receipts show the smaller eligible set. |
| Purge (erasure) | Run `JournalStore.purge` with its cascade policy. Then evict caches and rebuild. Statistics and text must equal the never-existed control. R03 C1 found them identical (12 of 12); toy T2 confirms only "rebuild with cascade" is. |
| Rebuild | Deterministic from durable records + policy. R03 replay was byte-identical across 203 files. |

**Replay vs erasure.** Replay requires inputs, while erasure destroys them. The resolution:
- Receipts keep **digests**, not text.
- After a purge, a replay of an old request yields "input erased" with matching pre-purge digests. It does not yield the text.
- The audit trail survives without the content. This mirrors LiteraryNLP's MARKED vs ERASE purge modes.

**Stale asynchronous writes** (toy results: X03). Any background job, such as summarising or indexing, captures the projection generation and its input digests. It may commit only if the generation is unchanged and every input is still admissible. In R03 toy T4:
- The unfenced store committed a summary of an erased note, and the erased content stayed reachable.
- The fenced store refused it.

Hindsight's code comment about late worker writes (H03) shows that the hazard is real.

### 4.7 Sequential whole-work reading vs targeted retrieval

**Sequential reading** (LIT-003 S1 style): prose in order up to the cutoff, with the reader's own journal carried forward.
- It has no selection bias and respects disclosure naturally.
- It loses remote material once the window is full. R03's P0 found the chapter-2 clue of a 47-chapter book at neither budget.
- Carrying the journal can reinforce early hypotheses (M10, P16).

**Targeted retrieval** finds remote clues: P1 and P2 found the M03 clue at both budgets. It is brittle in four places:
- paraphrase (M11);
- oblique links (P2 at 256 missed M08-A's thread link);
- inflected forms (no stemming);
- attribution (P1).

**Recommendation:**
- Use sequential reading as the primary channel whenever it fits.
- Add targeted retrieval as a **receipted supplement** when it does not.
- Get decisions by topic lookup, never by similarity.
- Treat reader notes as reader state, not evidence.

This is the shape LIT-003 slots 13–14 ("S1 hybrid") already name.

## 5. Interface with R02 (no second truth store)

**R03 provides.** A `RetrievalReceipt` with:
- the projection digest;
- eligible ids and text digests;
- the statistics digest;
- the ranking with scores;
- admitted ids, the stop point and words/tokens by section;
- the coverage signals;
- the policy and config digests.

It also provides packets, which are derived and disposable.

**R03 consumes from R02.** These are R02 evidence types, not R03 stores:
1. Evidence unit identity: record id plus exact span (`QuoteBinder`).
2. Attribution or perspective binding: a claim span linked to its speaker and attribution span (M06).
3. Source-family ids for testimony chains (M04).
4. Topic identity and state (open, closed, reopened) in `Ledger` (M11).
5. Story time and disclosure position, kept separate from record time (M07).
6. Cascade rules for claims derived from erased or revoked inputs (M12).

**Questions for R02:**
1. Is the minimal evidence unit the paragraph, the sentence or the span, and should packets carry spans instead of whole records?
2. Will attribution be stored as an explicit link, so that selection can pull it deterministically instead of relying on adjacency?
3. Are reader observations ever admissible as evidence, or only as reader state?
4. How is a topic identified across paraphrase? Author-assigned keys, aliases, or both?
5. How are source families assigned when one witness is relayed through several records?
6. When a revision negates a premise, is the old claim kept as superseded for retrospective modes, or erased?
7. Which R02 records are permitted in each projection (first reading, retrospective, author)?
8. What must a receipt contain for R02 to audit an abstention ("absence of evidence in the permitted set")?

## 6. Minimal LiteraryNLP changes (proposal only; Session 1 decides; nothing implemented)

The names are illustrative. Everything is JDK-only and lives in `literarynlp-core` unless stated.

1. **Request, policy and receipt types.**
   - `ContextRequest` (projection, query, budget, policy id).
   - `ContextPolicy`, which returns ranked candidate ids over the permitted records.
   - `RetrievalReceipt`, with a typed digest `sha256:retrieval-receipt.v1:…`.
2. **`ProjectionIndex`**: built per projection digest and held in a `ScopedCache` domain. It is evicted by the existing purge path.
3. **BM25 policy with the attribution-neighbour rule.** P1 and P2 are as frozen in R03. The small-budget neighbour restriction stays a hypothesis until it is tested.
4. **Packing.** Hand the ranked ids to BurrToken `EvidencePackets.build`, then count the final rendered request with `ExactBudget`.
5. **Author modes.** A `Ledger` lookup by topic key, rendered as a "decisions" section.
6. **Reader state.** Journal observations render in a separate, capped section and are never pooled with evidence.
7. **Async fence.** Background jobs commit only if the generation and input digests still match.
