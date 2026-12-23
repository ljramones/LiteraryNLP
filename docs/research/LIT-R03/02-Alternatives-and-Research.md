# 02 — Alternatives and research

**Status.** All five alternatives were evaluated from their source and documentation. **None was installed or run.** Source IDs refer to `07-Sources.csv`.

## 1. First pass on the same axes

Each assessment below is a source trace unless it is marked (doc) for documentation.

| Axis | Graphiti 1.0.1 (G) | Hindsight 1.4.1 (H) | Mem0 2.2.1 (ME) | Letta (LE) | Lucene 10.6.1 + JDK ledger (LU) |
|---|---|---|---|---|---|
| Pinned | `2019b922` (main) | `ff87705f` (main) | `01e71093` (main) | `8816d3a8` (main, README only); tag 0.16.8 `11315357` | tag `releases/lucene/10.6.1` → `e9bf7d4f` |
| License | Apache-2.0 | MIT | Apache-2.0 | Apache-2.0 | Apache-2.0 |
| Runtime | Python; graph DB (FalkorDB, falkordblite, Neo4j or Kuzu) | Python; Postgres ("pg0" embedded by default) | Python; Qdrant by default | V1 Python server retired to `archive`; product moved to TypeScript `letta-code` | JDK library, in process |
| Live inference on write | **Yes.** LLM entity and edge extraction, plus an embedder. | **Yes.** LLM fact extraction; OpenAI by default. | **Yes**, when `infer=True`: one LLM call per add. | **Yes.** The agent edits its own memory blocks. | **No** |
| Embedding default | external | local `BAAI/bge-small-en-v1.5`; local reranker | OpenAI | provider | none (lexical) |
| Time model | Bi-temporal edges (`valid_at`/`invalid_at` and `created_at`/`expired_at`) | `occurred_start/end`, `mentioned_at`, `created_at` | timestamps only | none | none (caller defines) |
| Correction semantics | An edge is invalidated by the order of `valid_at`. A correction ("never true") is conflated with a change ("stopped being true"). | Observations are invalidated when their source is deleted. Updates go through re-extraction. | ADD only. Explicit `update()` and `delete()`. | `memory_rethink` rewrites a whole block by LLM with no provenance. | caller-defined (ledger) |
| Erasure | `remove_episode` deletes single-episode edges and nodes. Multi-episode edges keep LLM `fact` text. No restoration of edges it invalidated. | `delete_document` removes units, links and observations. LLM traces kept unless a flag is set. A code comment admits late worker writes. | `delete()` writes `prev_value` into `~/.mem0/history.db` | block edit | Deleted docs stay in term statistics until merge (javadoc). **Per-projection rebuild avoids this.** |
| Provenance grain | episode | document; unit text is LLM-derived; no character spans | memory ID | none | exact (caller stores spans) |
| Read side effects | none traced | none traced in recall | none traced | the agent may write on read turns | **none** |
| Telemetry default | **PostHog on** (`GRAPHITI_TELEMETRY_ENABLED`) | LLM traces on, detail "full", 1-day retention | **PostHog on** (`MEM0_TELEMETRY`); `mem0.delete` event carries `memory_id` | provider | none |
| Determinism and replay | LLM-dependent | LLM-dependent | LLM-dependent | LLM-dependent | deterministic given the index and analyzer |
| Fit for a local Java reader | poor | moderate as a pattern; poor as a dependency | poor | poor | **good** |

**First-pass result.** Lucene plus a JDK ledger and Hindsight are the two strongest. Lucene is the only candidate that is deterministic, local, JDK-native and free of inference. Hindsight has the most complete evidence lifecycle (document linkage, evidence-quoted observations, document deletion, local embeddings and reranker). Graphiti's bi-temporal model is instructive, but it conflates correction with change and sends telemetry by default. Mem0 and Letta are agent-memory products whose writes are LLM decisions.

**Extra candidate.** None added. HippoRAG and RAPTOR are retrieval methods, not lifecycle systems, and neither would change the decision.

## 2. Deep trace A: Apache Lucene 10.6.1 with a JDK-only ledger

All points below are source trace (LU01–LU04).

**BM25.** `BM25Similarity` defaults to k1 1.2 and b 0.75, with `idf = log(1 + (docCount − docFreq + 0.5)/(docFreq + 0.5))`. This is the same formula the R03 harness declares.

**Statistics include deletions.** The `TermStatistics` and `CollectionStatistics` javadoc says: "Values may include statistics on deleted documents that have not yet been merged away." `IndexWriter.deleteDocuments` only marks deletions, and terms persist until a merge.

**Filters don't scope statistics.** `IndexSearcher.collectionStatistics` sums every leaf, and it can be overridden. A filter clause therefore restricts results, not statistics.

**Consequences for LiteraryNLP** (derivation, supported by R03 C2 and T2):
- A single shared Lucene index filtered by projection leaks hidden inputs through IDF and N. This is the same mechanism as R03's unsafe-statistics diagnostic, which changed statistics in 16 of 16 checks and exposed the existence of M02's private note through N.
- A delete-then-query sequence leaks erased text through statistics until a merge (toy T2, "purge with stale statistics").

**Safe pattern.** Build one small index **per projection digest** from the permitted records. Rebuild it on revision, erasure or policy change, and discard it afterwards; never delete within it. A book-sized projection is roughly 10⁵ words (derivation), so a rebuild is cheap.

**Ledger.** Lucene holds no truth. LiteraryNLP's journal, `Ledger`, `QuoteBinder` and `SealedAssessment` remain authoritative, and a retrieval index is disposable.

**Verdict.** This is the strongest *dependency* option if the JDK-only policy proves too slow or too weak. The R03 evidence does not yet require it: the stdlib BM25 handled every fixture deterministically.

## 3. Deep trace B: Hindsight 1.4.1

All points below are source trace (H01–H04) unless marked.

**Model** (`hindsight-api-slim/hindsight_api/models.py`):
- `Document` holds `id`, `bank_id`, `original_text` (nullable) and `content_hash`.
- `MemoryUnit` holds sentence-level LLM text, a `document_id` (no spans), `occurred_start/end`, `mentioned_at`, `created_at` and `fact_type`.
- There are three time axes: when it happened, when it was mentioned, and when it was recorded. That is closer to story time than Spector's single timestamp.

**Observations** (`engine/reflect/observations.py`). Each observation carries evidence entries with `memory_id` and an "exact quote from the memory unit". The quoted text is itself LLM-derived, not the source text. It also carries `proof_count` and trends.

**Recall.** Semantic, BM25, graph and temporal retrieval, fused with RRF, then a cross-encoder rerank, then token trimming.

**Text search** (config). The "native" default is Postgres `ts_rank_cd`, which has **no corpus IDF**. The GIN index is on `(bank_id, search_vector)` where btree_gin is available and bank-agnostic otherwise.

**Session turns** are indexed by their first and last 4 KB only. A clue in the middle of a long chapter would be invisible to text search (derivation).

**Deletion** (`memory_engine.py` `delete_document`, ≈12177). Deletes units and links and invalidates observations. LLM traces are deleted only if `HINDSIGHT_API_LLM_TRACE_DELETE_WITH_DOCUMENT` is set (default False; traces are kept 1 day at "full" detail). A comment admits that in-flight worker calls "can still land late". That is precisely the stale asynchronous write that R03's toy T4 shows a generation fence prevents.

**Defaults:**
- LLM provider "openai".
- Local embeddings `BAAI/bge-small-en-v1.5`, local reranker `hs-rerank-1`.
- Database "pg0". How pg0 obtains its binary was not traced, so that is **unknown**.
- `export_bank` and `import_bank` exist.

**Ideas worth taking, not dependencies:**
1. Separate time axes for story time, disclosure position and record time.
2. Evidence entries that name their source record.
3. Document-level cascade on delete.
4. An admission that late writes exist, which argues for a fence.

**Verdict.** Not a dependency: it needs Python and Postgres, LLM writes, an OpenAI default and trace retention. Use it as a design reference for the R02/R03 interface.

## 4. Graphiti, Mem0 and Letta (first pass, key traces)

**Graphiti** (G01–G04):
- `apply_temporal_invalidation` and `resolve_edge_contradictions` (`utils/maintenance/edge_operations.py` 771–845) run after LLM candidate detection, and invalidate purely by `valid_at` order (`edge.invalid_at = resolved_edge.valid_at`). In a novel, a retracted rumour (M09-B) and a changed residence (M07-A) would get the same treatment.
- `remove_episode` (`graphiti.py` ≈2337) does not restore edges the removed episode had invalidated (no path found).

**Mem0** (ME01–ME03):
- `add(infer=True)` makes one LLM call with `ADDITIVE_EXTRACTION_PROMPT`, passing existing similar memories as context, with MD5 exact-hash dedup. It only ADDs; there is no automatic update or delete.
- `delete()` copies the previous value into a local history database, so deletion leaves a copy by design.
- PostHog telemetry is on by default and includes the memory ID on delete.

**Letta** (LE01–LE03):
- The Python V1 server is archived and the product moved to TypeScript.
- At 0.16.8 the memory tools include `memory_rethink`, a full LLM rewrite of a block with no provenance and no read-only check in the tool body. The `read_only` field is deprecated on the update schema.
- The MemGPT idea of paging context under agent control is in the literature (P03). The product is not a fit.

## 5. Literature

Each entry gives the arXiv version I verified on 2026-12-23. Evidence class: paper result.

| ID | Paper | What it shows | Relevance |
|---|---|---|---|
| P01 | Lost in the Middle (2307.03172v3, TACL) | Use of relevant information drops when it sits mid-context. | Large windows are not used uniformly. Render order matters. |
| P02 | RAPTOR (2401.18059v1) | Recursive summary trees help multi-step QA. | Summaries are derived memory. In R03 they are never evidence (M09). |
| P03 | MemGPT (2310.08560v2) | OS-style paging of context by the agent. | An agent writing its own memory is a design pattern, not a fact store. |
| P04 | LongMemEval (2410.10813v2, ICLR 2025) | 500 questions. Commercial assistants drop about 30% over sustained interactions. | Conversation memory benchmark. No disclosure boundary. |
| P05 | LoCoMo (2402.17753v1) | About 300 turns and 9K tokens per conversation; long-range dialogue QA. | Short by novel standards. Facts about a speaker, not a narrator. |
| P06 | Beyond a Million Tokens (BEAM; 2510.27246v2) | 100 conversations, 2,000 questions, up to 10M tokens. The LIGHT memory framework gains 3.5–12.69%. | Gains from memory structure are real but bounded, and conversational. |
| P07 | NoCha (2406.16264v3, EMNLP 2024) | 1,001 true/false claim pairs over 67 books. No open-weight model above chance; GPT-4o 55.8%. Worse on speculative fiction and on claims needing global reasoning. | **Long context does not imply book understanding.** |
| P08 | FABLES (2404.01261v2, COLM 2024) | 3,158 claims about summaries of 26 books. Unfaithful claims concern events and character states. LLM raters correlate poorly with humans. | Derived summaries of novels are unreliable, and LLM judging is unreliable too. |
| P09 | RULER (2404.06654v3, COLM 2024) | Effective context is much shorter than the claimed window. | Do not size budgets by the advertised window. |
| P10 | NoLiMa (2502.05167v3, ICML 2025) | Without literal overlap, 11 of 13 models fall below 50% of their short-context baseline at 32K. GPT-4o drops from 99.3 to 69.7. | **Lexical retrieval scores overstate use**, and the reader also depends on literal overlap (M08, M10-B, M11). |
| P11 | Long-Context LLMs Meet RAG (2410.05983v1) | Quality first rises, then falls as more passages are added. Hard negatives hurt. | More retrieved text can make answers worse (a negative result). |
| P12 | Retrieval meets Long Context (2310.03025v2, ICLR 2024) | A 4K window with retrieval is comparable to a 16K window. | Selection can substitute for window size. |
| P13 | Zep (2501.13956v1) | DMR 94.8 vs 93.4 for MemGPT. | Vendor paper; small margin. |
| P14 | Mem0 (2504.19413v1) | Vendor LoCoMo results. | Vendor paper. |
| P15 | Hindsight (2512.12818v1) | Vendor description of retain, recall and reflect. | Vendor paper. |
| P16 | Unable to Forget (2506.08184v3) | As interfering updates accumulate, accuracy falls log-linearly toward zero. | **Proactive interference.** Stale versions in context hurt (M09, M10). |
| P17 | MemoryAgentBench (2507.05257v4) | Four competencies, including selective forgetting, which current systems handle poorly. | Forgetting must be designed, not hoped for. |
| P18 | HippoRAG (2405.14831v3, NeurIPS 2024) | Graph-based associative retrieval for multi-hop questions. | Possible future method. Not a lifecycle system. |
| P19 | NovelQA (2403.12766v3, ICLR 2025) | Long-novel QA. Models are weak on multi-hop and detail questions. | Book-length benchmark. |
| P20 | Do Conversational Agents Need Explicit Memory? (2610.24671v1, 2026-10-17) | Six explicit memory systems vs raw-history RAG on LongMemEval-S and BEAM-100K: "only localized gains… no consistent advantage". Some fail to preserve evidence, others to retrieve it. Construction can take hours per conversation. | **The negative result.** It directly challenges the need for a cognitive memory engine. |

**Negative results.** These directly challenge the assumption that a cognitive memory engine is needed:
- P20 is the most direct: explicit memory gave no consistent gain over raw-history retrieval.
- P11 shows more retrieved context can lower quality.
- P16 shows retained stale versions actively interfere.

**A failure conversation benchmarks hide but novels expose.** Conversation benchmarks (P04–P06, P13–P15) treat every earlier turn as admissible, and every utterance as the speaker's own testimony. Novels break both assumptions:
1. **Disclosure position.** A first reading may not see later chapters or author notes. R03's M01 and M02 show that a policy can be exact here only if scope is applied before statistics. Spector's per-partition BM25 and Lucene's filter-only statistics both violate this unless the index is built per projection.
2. **Reported speech.** In M06-B the attribution sits in a different paragraph from the claim. P1, a pure BM25 policy, dropped the attribution at both budgets. Conversation benchmarks never need to separate who said something from what happened.
3. **Revisions of the source itself.** Conversations are append-only, but novels are edited. M09-B negates a premise, and stale summaries or old editions would carry the false premise forward (P16).

**Why a large window and high retrieval scores do not guarantee effective use:**
- Retrieval metrics score the packet, not the reader.
- P01 and P09 show that position and effective length limit use.
- P10 shows that readers rely on literal overlap.
- P07 and P08 show that book-level claims and summaries fail even with the text in context.
- P11 shows that extra passages can hurt.
- R03's C5 diagnostic shows that for all 24 variants the required evidence *fits* in 256 words, so the binding constraint is selection, not window size. Whether a reader uses a correct packet is a separate question, designed but not run, in `06-Future-Experiments.md` Q2.
