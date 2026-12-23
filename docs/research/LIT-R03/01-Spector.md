# 01 — Spector in depth

**Status:** I inspected Spector's source and documentation. **I did not build, install, launch or run it.** Every runtime property below is unverified unless it cites an upstream test, and even those count as upstream evidence, not R03 evidence. Source IDs refer to `07-Sources.csv`.

**Evidence classes used in this document:**
- **source trace**: I read the code at the pinned revision.
- **upstream test**: a test exists upstream. I did not run it.
- **documentation**: the project's own docs.
- **derivation**: my inference from the above.
- **unknown**: not established either way.

## 1. Identity and pins

| Item | Value | Class | Source |
|---|---|---|---|
| Repository | github.com/spectrayan/spector. Apache-2.0. Created 2026-05-13. Last push 2026-12-22. 30 stars, 117 open issues (2026-12-23). | documentation (API) | SP01, SP37 |
| Traced revision | `main` @ `f361e7c6b2950edb18a9d30447b6fe40ed8edbfa` | source trace | SP01, SP03 |
| Latest release | `v0.1.0-beta.1`, 2026-10-21, not marked prerelease. Annotated tag object `b9e847c9…` → commit `23e04d9ef729166f5b5c44f28a3e349b7c1399ee`. Assets: `spector.jar` + sha256. | documentation (API) | SP02 |
| Release vs traced code | `main` is **32 commits ahead** of the tag. The fixes traced below all land after the release, so **the traced erasure semantics are unreleased**:<br>• forget cascade, merge provenance and fail-closed contradictions (#1144–#1148)<br>• purge-after-forget (#1157)<br>• startup failure on an embedding-fingerprint mismatch (#1174)<br>• CRC32C (#1198)<br>• WAL durability fences (#1204)<br>• engine write fencing (#1211) | source trace | SP03 |
| Maven Central | `search.maven.org` query `g:com.spectrayan` returned 0 artifacts. The docs name a `spector-client` coordinate, but it was not found on Central. | documentation | SP04 |
| Terms | Apache-2.0. The `NOTICE` adds "MUST provide visible attribution… 'Powered by Spector'" plus a trademark policy, and a CLA exists. **Flag for counsel:** NOTICE text cannot add obligations beyond Apache-2.0 §4(d), but the project clearly expects attribution. | documentation | SP32 |

## 2. Build, Java deployment and local operation

**Toolchain** (source trace, SP05–SP07). The toolchain is Java 25 across 28 Maven modules. Every module compiles with `--add-modules jdk.incubator.vector --enable-preview`. The tests add:
- `--enable-native-access=ALL-UNNAMED`
- several `--add-opens`
- `-Dnet.bytebuddy.experimental=true`

**Modules.** Only `spector-kernel` has a `module-info`, which `requires jdk.incubator.vector`. Everything else runs on the classpath.

**Vector API spread** (source trace). Vector API usage appears in core (25 files), cpu (5), gpu (4), hdc (2), index (2), kernel, cli and mcp. The docs say this usage is "centralized in spector-core", which does not match the code (documentation vs source).

**Preview API.** `ConcurrentTasks` imports `java.util.concurrent.StructuredTaskScope`, a JDK 25 **preview** API, directly (SP07 lines 31–32). It also has a reflective `Class.forName` fallback (line 82).

*Derivation:* classes that touch a preview API are compiled as preview class files (minor version 65535). They load only on the **exact** JDK feature release with `--enable-preview`. A LiteraryNLP deployment that embeds Spector would therefore be pinned to JDK 25 with preview enabled. Verify with `javap -v` before any decision.

**Native memory.** `java.lang.foreign` appears in 137 files and the native `Linker` in 10. That means off-heap stores and native access, which is a different failure surface from LiteraryNLP's JDK-only core.

**Platforms.** CI covers x86_64 and `ubuntu-24.04-arm`. Apple Silicon is not in the matrix; the docs claim the same NEON path applies (documentation, SP36). The NPX launcher downloads `spector.jar` if no daemon is running, so R03 policy would forbid that route.

**Embedding and providers** (source trace, SP33):
- The default embedding type is `ollama`, with `nomic-embed-text` at `http://localhost:11434`.
- Generation defaults to `llama3.2`, falling back to `qwen3:0.6b`.
- The providers module bundles langchain4j connectors for OpenAI, Anthropic, Gemini, Mistral, Azure and Ollama. It also bundles ONNX all-MiniLM-L6-v2 (quantized), onnxruntime and DJL tokenizers.
- Micrometer telemetry flags default to on. I found no outbound exporter in the embedded modules.

**Unknown:** behaviour with no embedder configured. The docs offer `KEYWORD_ONLY`, but I did not trace whether startup demands an embedder. Fingerprint checks on start (#1174) suggest it may.

## 3. Four tiers and query semantics

**Tiers** (documentation, SP08):
- **Working:** a circular buffer of 100.
- **Episodic:** 10K partitions with a WAL. Lifecycle ACTIVE → SEALED → CONSOLIDATING → CRYSTALLIZED → ARCHIVED.
- **Semantic:** written by explicit `remember` or produced by LLM `reflect`.
- **Procedural:** 5,000 slots, decay-resistant.

**Retrieval** (documentation, SP09). Dense HNSW, BM25, SPLADE and ColBERT are fused by RRF (k = 60), then expanded by graph traversal (Hebbian, entity, temporal, hyperedge). Modes: `HYBRID` (default), `KEYWORD_ONLY`, `VECTOR_ONLY`, `SPLADE`, `SPLADE_HYBRID`, `LI_LSR`, `COLBERT_RERANK`, `FULL_STACK`.

**BM25 in code** (source trace, SP30):
- `BM25Index` uses k1 1.2 and b 0.75, with global `totalDocs` and `avgDocLength`. `search(query, k)` takes no filter.
- `MemoryBM25Index` keeps **one BM25 index per partition** and merges **raw scores** across partitions whose IDF tables differ.
- Statistics therefore come from whatever the partition holds, not from the permitted projection.

*Derivation:* scope cannot come before statistics inside one store. That is exactly the leak R03's C2 diagnostic demonstrates on fixtures: under unsafe statistics, the receipt's N alone reveals a hidden author note.

## 4. Read side effects (the decisive finding)

| Mechanism | What the code does | Class | Source |
|---|---|---|---|
| Default mode | `DEFAULT_RECALL_MODE = "LEARN"` (`SpectorPropertyConstants`:1311). `DEFAULT_RECALL_SCORING_MODE = "COGNITIVE"` (:1240). | source trace | SP11 |
| LEARN | `RecallMode` javadoc: recall mutates state. `RecallPathway` fires listeners asynchronously via `ConcurrentTasks.fireAndForget` (459–463). Session bookkeeping runs when `opts == null` or LEARN (473), so **null options are treated as LEARN**. `recallHistory.record(...)` is called in LEARN (478–481). | source trace | SP10, SP12 |
| OBSERVE | Documented as mutating nothing. `RecallModeTest.observeModeReadsWithoutIncrementing` covers the direct path. | upstream test | SP29 |
| ASSOCIATIVE gap | `recallAssociative` (590 ff.) ends with `recallHistory.record(r.synapticTags())` for every final result, **without a recall-mode check** (657–661), so OBSERVE is not side-effect-free there. Its fallback rebuilds `RecallOptions` from topK, profile, scoring mode, recall mode and synaptic filter only, **dropping memory types, time bounds, `allowFuture` and `minTrustScore`**. | source trace | SP12 |
| Habituation and inhibition of return | `SalienceAndHabituationScorer` returns early only in `SIMILARITY` (line 100). Otherwise LEARN calls `recordAndComputePenalty(id)` and OBSERVE calls `currentPenalty(id)` (107–108). Both apply `computeInhibitionOfReturn(id, nowMs)` (wall clock, 109) and a 0.5× satiation penalty. `HabituationPenalty` keeps an in-memory map keyed by plain memory ID, with no persistence, so **a restart changes scores**. | source trace | SP14, SP15 |
| Reconsolidation | LEARN recalls append ACT-R recall timestamps (an 8-slot ring) and raise `recallCount` and storage strength, at most once per 5 minutes per item. Co-activation and STDP edges come from score-ordered results. `CoActivationMemory` is off-heap, so persistence is mixed. | source trace | SP16, SP17 |

**Consequence** (derivation, illustrated by R03 toy T1, which is generic and not Spector):
- When a store strengthens what it returns, the final packet depends on the query history, not only on (text, scope, query).
- In T1, asking at chapters 3–7 moved a correction from rank 6 to rank 7 and reordered the top five. The correction still fitted in 256 words in that toy.
- With a LEARN default, a reading run cannot be replayed from its inputs alone.

## 5. Isolation

**Per-namespace state** (source trace, SP18). Each `DefaultSpectorMemory` carries a `namespaceId`, and `SpectorNamespaceManager` uses per-namespace directories.

**Shared pathways.** `SpectorRuntime.attach` (176–262) shares the remember, recall, reflect, dream and wander pathways across namespaces. The shared `RecallPathway` is **captured from the first attached instance** (≈230–236). Its habituation map, satiation cache, recall history and fallback index therefore belong to whichever namespace attached first, keyed by plain memory ID.

**What the upstream test covers** (upstream test, SP19). `EngineSharingIsolationTest` asserts `isSameAs` for the shared pathway and checks cross-namespace result **IDs only**. It does not compare scores or state.

**Verdict.** A namespace alone does not establish causal isolation. With `attach`, one reader's history can shift another reader's scores. Only separate runtimes, or a runtime test showing identical scores under any attach order, would establish isolation.

## 6. Time

These points are source trace:
- Each engram has one timestamp. `RememberContext.overrideTimestampMs` and a metadata map exist.
- Recall time is `replayTimestamp` if given, otherwise `System.currentTimeMillis()`.
- Decay is on by default (half-life 30 days, floor 0.10, exponent 0.15).
- Circadian consolidation is on by default:
  - volume trigger 100, time trigger 1 h;
  - decay-prune threshold 0.05;
  - interference threshold 0.12 with factor 0.7;
  - tombstone threshold 0.30.
- AISME background decay runs every 300 s. Wander and dream are off.
- `allowFuture` defaults to false. `includeContradictions` defaults to false, so contradicted records are hidden.

**Fit with novels** (derivation). There is no story-time axis. A flashback (M07) and the present share a single wall-clock timestamp unless the caller encodes story time in metadata, and no traced scorer reads that metadata. Wall-clock decay makes the same reading score differently on different days.

## 7. Write, update and correction

- **Silent no-op on update** (source trace, SP20). `DedupGuardRelay` short-circuits silently when the ID already exists. Re-remembering a revised paragraph under its stable ID therefore does nothing, and there is no update API. M09-B (premise negated in edition 2) cannot be represented in place.
  - Workarounds: forget/purge followed by a fresh write, or edition-qualified IDs.
- **Write-order-dependent importance** (source trace, SP21). `DopaminergicSurpriseRelay` sets importance from the nearest distance to existing vectors and a running z-score. Ingesting the same book in a different order yields different importances.
- **Contradiction** (source trace, SP22). `CadpContradictionResolver.determineWinnerLoser` decides on the newest `timestampMs`, then higher storage strength (which LEARN recall raises), then the lower ID. The loser is marked contradicted, its temporal facts are retracted, and a hyperedge is created.
  - *Derivation:* in a novel, a later scene is not a correction of an earlier one. M07's flashback and M09's revision both break the newest-wins rule.
- **Consolidation** (source trace, SP23). `AbstractConsolidator` merges only on a COMPATIBLE verdict from an LLM `ContradictionDetector`, so the merge path needs live inference. Without a verdict, pairs are skipped (fail-closed). `EagerConsolidator` applies CADP without merging.
  - The docs (`interference.md`) describe a write-time L2 merge. In the code, the write guard is ID-only (documentation/source **discrepancy**, SP24).
- **Provenance** (source trace and documentation, SP34). ADR-0029 rows store a session, target, **turn range** and source ID. These are turn ranges, not exact character spans. LiteraryNLP's `QuoteBinder` requires exact spans, so Spector provenance cannot replace it.

## 8. Correction, erasure and rebuild

**forget** (`forgetWithResult`, 1552 ff., source trace, SP25):
- The default cascade is `FLAG`: derived memories are only marked retracted.
- `TOMBSTONE` tombstones single-source derivatives, and `REPORT` only reports.
- The cascade needs a provenance memory.
- `tombstoneInternal` (1624–1629) writes `wal.appendForget` and calls `index.retire`, whose comment says the "bytes are still on disk".
- **forget does not remove the BM25 entry.**

**purge** (`purge`, 1718–1848, source trace, SP26):
1. `wal.appendPurge` first (1754), refusing if it fails.
2. Graph detach.
3. Payload zeroing.
4. `index.eraseText` (1790), which is retained if dedup shares the text.
5. `bm25Index.remove` (1795).
6. `index.remove`.

**purge has no derived-memory cascade.**
- `RETAINED_HEADER_FIELDS` (1821) keeps header version, flags, timestamp, importance, valence, arousal, encoding profile/alpha/beta and soul_version.
- `PurgeEndToEndTest` lists `UNREACHABLE_COPIES`: DR exports, replica disks, cold-tier objects, filesystem snapshots/backups, WAL segments before the last checkpoint, and OS page cache/SSD remnants.
- Its `DISCLOSURE_TEXT` states "No cryptographic erasure… no data-encryption key exists".
- That **conflicts** with the beta.1 encryption/BYOK claims (documentation vs source; SP02, SP35).

Upstream integration tests (`ForgetCascadeIntegrationTest`, `ForgetAndVacuumHonestyTest`, `PurgeAfterForgetTest`) cover cascade and purge-after-forget. They are upstream tests that R03 did not run (SP28).

**Reconciliation.** `IndexReconcileEngine` removes stale BM25 entries in time-sliced background repair, so statistics converge eventually, not at the moment of erasure.

**What R03's toy T2 shows** (generic, not Spector). Only "rebuild from permitted records with cascade" is indistinguishable from the never-existed control:
- Hide-only and purge-without-cascade both leaked a prohibited span.
- Cascade with stale statistics kept the text clean but left statistics and rankings different.

## 9. One invented item, traced end to end

The item is the M01 paragraph "The harbour ledger lived in the locked drawer of the customs office…". Each step below is a source trace; none was run.

| Step | Path (files and symbols) | What happens | What would go wrong for a reader |
|---|---|---|---|
| Write | `remember` → relays `DedupGuardRelay` → `TombstoneGuardRelay` → `DopaminergicSurpriseRelay` → `SynapticTagTransductionRelay` → `KnowledgeGraphEnrichmentRelay` → `CorticalWriteTransactionRelay` → `SynapticGraphLinkingRelay` | It gets an ID, embedding, importance (order-dependent), tags and graph links. Episodic partition with WAL. | Importance depends on what was ingested first. Graph enrichment may call extractors. |
| Recall | `DefaultSpectorMemory.recall` (1404; SP13) → `RecallPathway.execute(null, signal)`, then session-buffer merge, release gate and `stampCosine` | Hybrid retrieval, cognitive scoring, habituation and inhibition of return. In LEARN, async listeners. | The same question asked twice returns different scores, and a restart resets habituation. |
| Update | Re-`remember` with the same ID → `DedupGuardRelay` short-circuits | **Nothing changes.** | A revised edition silently keeps the old text (M09-B). |
| Consolidation | Circadian trigger → CADP (newest wins); LLM consolidator if configured | The older of two conflicting items loses and is hidden by default (`includeContradictions` false). | A flashback or an earlier clue can be hidden as "contradicted". |
| Restart | WAL replay, off-heap stores; in-memory habituation and satiation are lost | Persistent parts return, transient scoring state resets. | Scores before and after a restart differ (unknown magnitude). |
| Removal | `forgetWithResult` (FLAG) or `purge` | forget keeps the bytes, the BM25 entry and the derivatives (flagged). purge zeroes the payload and removes BM25 but has no derived cascade, retains header fields, and leaves listed copies. | Derived summaries outlive their source unless TOMBSTONE cascade is used before the purge. Backups persist. |

## 10. Adoption and benchmarks

**Adoption** (documentation, SP01). Thirty stars and 117 open issues on a seven-month-old repository. One beta release, not on Maven Central.

**Benchmarks** (documentation, SP31):
- **MindSpan** is vendor-made: 200/200 over 19,512 records.
- **LongMemEval:** the headline is 91–94%, but the table's "100% QA, 5W/5T/0L" comes from a **10-query single persona** using hosted `gemini-embedding-001`.
- **LoCoMo:** 83.42–85% J-score, judged by an LLM with a hosted generator.
- **Latency** excludes embedding and generation and follows a 20-query JIT warm-up. First queries take 350–800 ms. No hardware is stated.
- Competitor numbers are labelled "published", not rerun.

**Read-across to R03:**
- **paper result:** "Do Conversational Agents Need Explicit Memory?" (P20) found six explicit memory systems gave no consistent advantage over strong raw-history RAG.
- **derivation:** no Spector benchmark tests first-reading boundaries, revisions or erasure.

## 11. Verdict per use

| Use | Verdict | Why | Evidence class |
|---|---|---|---|
| Disposable retrieval accelerator | **Not now. Possible later only under strict configuration and a passed runtime test.** | The only role where losing state is harmless. Still blocked by preview/incubator pinning, LEARN default, shared-pathway state, wall-clock scoring and per-partition statistics. The R03 JDK BM25 policy already does the accelerator job for book-sized corpora. | source trace + derivation |
| Per-reading working memory | **No.** | Read side effects break replay. `attach` shares state across readers. No story-time axis. Newest-wins contradiction misreads flashbacks and revisions. | source trace |
| Author collaboration memory | **No, for now.** | No update path, CADP recency, LLM-dependent consolidation, turn-range provenance and unreleased erasure fixes. Author decisions need topic-keyed, auditable records (the M11 lesson), which LiteraryNLP's `Ledger` already models. | source trace + R03 run (M11) |
| Authoritative evidence storage | **Never.** | No exact spans. Retained header fields and copies after purge. Contradicted records hidden by default. Importance and strength drift. LiteraryNLP's journal, `QuoteBinder` and sealed assessments are the authority. | source trace |

## 12. If it is ever used as an accelerator

These are configuration requirements, not product facts.

**Disable or set:**
- Set `recallMode = OBSERVE` explicitly on every call, never null.
- Set `scoringMode = SIMILARITY`, which bypasses habituation, inhibition of return, decay and tags.
- Never use ASSOCIATIVE.
- `KEYWORD_ONLY`, or a fixed local embedder with a pinned fingerprint.
- Consolidation, reflect, dream, wander and AISME decay off.
- Fix `replayTimestamp`.
- One **separate runtime per projection**: no `attach`.
- Namespaced, edition-qualified IDs.
- Telemetry off.
- No NPX launcher.

**Rebuild rule.** Never update in place. For every projection change, revision, erasure or policy change:
1. discard the store;
2. rebuild it from LiteraryNLP's permitted records;
3. verify a digest of the eligible record set against the receipt.

**Smallest decisive runtime test.** This is a plan only, and is detailed in `06-Future-Experiments.md` Q1:
- Build v0.1.0-beta.1 from source on an isolated machine.
- Check `javap -v` for preview class files.
- Then, with zero LLM calls and KEYWORD_ONLY:
  - ingest the R03 M01, M02 and M12 fixtures into two runtimes and two attached namespaces;
  - issue the same query 3× in OBSERVE+SIMILARITY;
  - restart;
  - forget, then purge an item;
  - compare IDs **and scores** against a never-existed control.

**Pass condition.** Identical ordered IDs and scores across repeats, attach orders and restarts, and no score influence from the purged item. Failing any one leaves the verdicts above unchanged. Passing all of them upgrades only the accelerator verdict, to "eligible for a bounded trial".

## 13. Verified, unverified, unknown

| Statement | Status |
|---|---|
| Defaults LEARN/COGNITIVE, null options treated as LEARN, ungated `recallHistory.record` in ASSOCIATIVE, shared recall pathway captured from the first attach, ID-only dedup, CADP recency, purge order and retained fields, BM25 per partition with no filter | source trace (pinned SHA) |
| OBSERVE does not increment on the direct path; purge end-to-end disclosures; namespace result-ID separation | upstream tests, not run by R03 |
| Builds on JDK 25; runs on Apple Silicon; behaviour with no embedder; latency; benchmark figures | **unverified** (documentation or unknown) |
| Effect size of read side effects on real recall rankings | **unknown**. Only R03's generic toy T1 illustrates the mechanism. |
