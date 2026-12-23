# 02 · Architecture decision

**Labels:** [INS] inspected at `92f845f` · [DOC] documented by LIT-002, not re-run · [R02] derived here · [PRO] proposed · [EST] estimate, not measured.

No capability below gets credit unless it exists in the pinned code.

## 1 · Recommendation now

**Option A: keep the reasoning inside LiteraryNLP.** Make three small in-place changes (§9), and extract nothing.

| Option | What it means | Observed support for the benefit | Main cost or risk | Reversibility | Disposition |
|---|---|---|---|---|---|
| **A** keep inside | `ontology`, `revision`, `journal` and `contract` stay packages of `org.dynamisengine.literarynlp` | Every concept that transferred in case D is already implemented there [INS] | Literary assumptions can leak into general logic, and extraction cost grows with coupling | High: extraction stays possible later | **Recommended** |
| **B** share contracts only | Publish interfaces and JSON schemas for record, lineage, claim and time, with no shared code | None: no second consumer exists to validate the contracts | Contracts frozen before a second domain is known. Case D would already change three of them (T-1, T-2, T-4) | Medium: published contracts become obligations | Defer |
| **C** extract a small embedded Java library | A new JPMS module that LiteraryNLP requires | None measured: no duplication exists yet | About 6,600 lines with four coupling points to abstract (§8). Breaks `consumer-v2` exports, or needs façades | Low to medium | Reject now |
| **D** adopt or adapt existing components | TweetyProject, ProvToolbox, pgmpy, Argdown | Partial: PROV vocabulary fits lineage export. Nothing else fits without loss ([01 §4](01-Research-Synthesis.md)) | Licence conflict (Tweety: GPL vs LGPL), formalisation cost, Python interop (pgmpy) | Adopting ideas: high. Adopting code: low | Adapt ideas only. ProvToolbox for a future export |

**Why A** [R02]:

1. **There is no second consumer.**
   - The analyst domain exists here only as invented cases.
   - The maintainers' wider workspace guidance admits a type to a shared core "only when two or more unrelated components need the same contract" [INS; internal guidance outside this repository, so readers cannot check it here].
2. **The transfer test cuts against extraction.**
   - What transfers is already built.
   - What a second domain adds, LiteraryNLP does not need. A core designed now would be either incomplete or bloated ([change log](03-Cases/D-Transfer-Change-Log.md)).
3. **The bottleneck is elsewhere.**
   - Nothing populates the ontology from text: R01 found this, and R02 agrees.
   - Shared reasoning machinery would make no reading better.
4. **The empirical case for reasoning structure is about auditability, not accuracy** ([01 §1, P-1](01-Research-Synthesis.md)). Auditability is already a LiteraryNLP feature.

**Strongest argument against** [R02]:

- Option A lets literary assumptions harden inside general logic.
  - `OntologyStore.View` is typed by `Scope.Audience` (AUTHOR, READER) [INS].
  - `revision.Premise` and `Alignment` anchor on manuscript `ByteSpan` and `TextItem` [INS].
- Each release adds coupling, so a later extraction costs more.
- The case A defect, cycle double counting, is a *general* reasoning bug living in a literary package. It is exactly the kind of thing a shared, independently tested core would catch.

**Mitigation:**

- An import-boundary test (§9, change 3) keeps today's coupling from growing.
- The cycle fix lands where the bug is.

**Conditions that would change the recommendation:**

| Trigger | Move to |
|---|---|
| A second, real (not invented) product commits to using records, lineage or revision within a planning horizon | **C**, starting from `contract` + `journal` |
| A partner or user demands exchange: lineage export, or claim exchange with an analyst tool | **B-lite**: a PROV-DM export of lineage only ([S25]), without sharing internals |
| Two implementations of the same contract appear in separate products (measured duplication) | **C** |
| The falsification experiment in [05](05-Evaluation-and-Paper.md) shows the richer design beats the ledger baseline on lineage queries, with no burden penalty | Strengthens a later C; does not by itself justify it |
| The experiment shows no gain over the ledger baseline | Stay at **A**, and consider *removing* unused ontology types (R01's "overdesigned") |

**Would an external service ever earn its operational cost?**

- **Not for reasoning.** The computations are small, deterministic and local. LiteraryNLP must work offline, and the commission forbids external inference here.
- **A service could earn its cost in one situation**: many analysts or organisations needing a *shared, authoritative* lineage record, with concurrent writers, access control and audit. That is a provenance registry, not a reasoning engine.
- For one author on one machine, never.

## 2 · Dependency diagram and responsibility table

**Current shape (0.2.0, inspected).** The core module requires only `java.management`, and has no runtime dependencies besides JUnit for tests [INS: `module-info.java`, `literarynlp-core/pom.xml`].

```mermaid
flowchart TB
  subgraph App["Applications (literary)"]
    CLI["cli / run.FirstReadingRun"]
  end
  subgraph Lit["Literary domain (stays)"]
    SRC["source · text · span — ingestion, manifest, anchors"]
    SCO["scope · reading — projection, audience, cutoffs"]
    ASM["assessment — seal/store/present"]
    INT["interview — AuthorInterview (sole author authority)"]
    CAST["cast · analysis · provider — reading from text"]
  end
  subgraph Gen["Domain-neutral in substance (candidate core, NOT extracted)"]
    CON["contract — TypedDigest, CanonicalJson, Outcome"]
    JOU["journal — JournalStore, append, purge"]
    REV["revision — Ledger, Premise, RevisionHistory, Alignment"]
    ONT["ontology — OntRecord, Reasoner, IdentityGraph, TemporalNetwork"]
  end
  CLI --> INT & ASM & SCO & CAST
  INT --> REV & JOU
  ASM --> SCO
  SCO --> SRC
  CAST --> SRC
  ONT --> CON
  REV --> CON
  JOU --> CON
  ONT -. "Scope.Audience (1 file)" .-> SCO
  ONT -. "ByteSpan (1 file)" .-> SRC
  REV -. "TextItem, ItemSpan, ByteSpan (4 files)" .-> SRC
  JOU -. "interview.Decision (V1Migration only)" .-> INT
```

The dotted edges are the **only** places where the candidate core depends on literary packages [INS: `git grep` of imports at `92f845f`]. Any extraction would have to cut them, and §9's boundary test freezes them.

| Responsibility | Owner now (0.2.0) | Domain-neutral? | Under A | Under C |
|---|---|---|---|---|
| Ingestion | `source` (manifest roles, `ImportAdmission`) | No: manuscript formats | stays | stays literary |
| Immutable source records | `source` records + `journal.Entry` + `contract` digests | Yes in substance | stays | core: `contract`, `journal` |
| Claim interpretation (text → propositions) | `ontology.Proposition` and `Uptake`, **populated by nothing from text** (R01) | No: depends on a reader | stays; LIT-003 | stays literary |
| Perspective projection | `scope.Scope`, `Projection`, `OntologyStore.View(Audience, world, branch, cutoff)` | Partly: audience is literary, cutoff is general | stays | core view with a generic audience; literary audiences in LiteraryNLP |
| Inference | `ontology.Reasoner` (R1–R12), `IdentityGraph`, `TemporalNetwork` | Mostly yes | stays (with the cycle fix) | core |
| Assessment | `assessment.Assessments` | No: presentation | stays | stays |
| Interview | `interview.AuthorInterview` | No | stays | stays: **the sole author authority** |
| Decisions | `revision.Ledger`, `Premise`, `Topic`; `journal.JournalStore` | The ledger mechanics are; the authority rules are not | stays | mechanics in core; the authority policy stays literary |
| Applications | `cli`, `run`, demos | No | stays | stays |

## 3 · Minimal glossary and conceptual schema

The concepts are the frozen [shared concepts v1](03-Cases/01-Shared-Concepts-v1.md), SC-01 to SC-14. [PRO]

**Stable IDs.** Every record, claim, proposition, family and decision has a typed, content-derived ID, as `contract.TypedDigest` already does [INS].

- A **claim** ID digests (record ID, holder, proposition ID, anchor). It never digests the wording alone. **Identical wording from two witnesses therefore gives two claim IDs.**
- A **proposition** ID digests the normalised predicate and arguments. Equivalence between propositions is a separate, revisable *comparison record*. It is never an ID merge.
- **Versioning.** Every record names its schema (for example `…claim.v1`). A schema change is a new version string, and old records are read by version. This follows LiteraryNLP's own `literarynlp.*.v1` schema names [INS: `docs/lit-002/SCHEMAS.md`].

### One filled record

Case A, R3, the paraphrase:

```json
{
  "schema": "r02.claim.v1",
  "id": "clm:3b1e…",
  "record": "rec:A-R3",
  "holder": "agt:handover-writer",
  "proposition": "prp:receipt(order7, bay4, d1)",
  "polarity": "affirmed",
  "modality": "asserted",
  "time": { "event": "d1 afternoon (vague)", "recorded": "d1T18:00" },
  "scope": "order 7 at Bay 4",
  "attribution": null,
  "lineage": [ { "from": "rec:A-R2", "kind": "paraphrase", "basis": "editor history", "status": "established" } ],
  "comparisons": [ { "with": "clm:A-R1", "result": "EQUIVALENT", "proposedBy": "lexical-overlap", "confirmedBy": "analyst", "status": "confirmed" } ],
  "visibility": "analyst",
  "origin": "SOURCE_EXTRACTION"
}
```

### Derivation trace

How "one family, support = one report" is reached:

| Step | Operation | Kind | Input → output |
|---|---|---|---|
| 1 | Comparison: R3 vs R1 | **human-confirmed** proposal | EQUIVALENT, so R3 carries `prp:receipt(…)` |
| 2 | Lineage walk, cycle-safe | deterministic | R3 → R2 → R1. R11 ↔ R12 is a cycle, resolved by record lineage to R6 → R1 |
| 3 | Family | deterministic | all 12 records → `fam:A-R1` (one origin) |
| 4 | Support | computed from analyst inputs | LR = 8 (one family) → P = 2/3 at prior 0.20 |
| 5 | Private retraction P1 | analyst assumption | family LR treated as 1 → P back to the prior (stated, not computed) |

**Omitted on purpose:**

- Per-source reliability scores.
- Argument structure (attack and support graphs).
- Quantitative claims (T-2).
- Process dependencies (T-4).
- A predicate ontology.
- Any probability on literary interpretations.

## 4 · The claim-comparison rule

The comparison takes two claims and returns one of: EQUIVALENT · CONFLICT · TESTIMONY_DISAGREEMENT · SELF_REVISION · DIFFERS(time \| scope \| modality \| units) · UNRESOLVED(reason).

The steps run in order, and the first one that decides wins. [PRO]

| # | Dimension | Rule | 0.2.0 behaviour [INS `Reasoner.compare`] |
|---|---|---|---|
| 1 | Holders | Different holders are **never one claim**, even with identical wording. The comparison is between their propositions. | Same |
| 2 | Attribution and quotation | Unwrap "X says Y says p" into a holder path. Compare the innermost propositions. A quotation of p is **not** an assertion of p by the quoter (PROV quotation, [S25 §5.2.3]). | Partial: `discourse` must match for EQUIVALENT |
| 3 | Uncertain identity | If any argument's referent is unresolved in the view ("Hask" vs "Merrin") → **UNRESOLVED(identity)** | Not checked in `compare` |
| 4 | Time | Disjoint anchors → DIFFERS(time). One side vague or missing → **UNRESOLVED(time)**, **not** UNRELATED | **Returns UNRELATED when an anchor is missing, which is a false split** |
| 5 | Scope | Different scope (order 7 vs all orders; 1 h vs 24 h) → DIFFERS(scope) | Not checked |
| 6 | Units and quantity | Normalise the units. Magnitudes with intervals → UNRESOLVED(quantity); outside v1 (T-2). | Not checked |
| 7 | Modality | Asserted, possible, wished or denied → DIFFERS(modality) when they differ | MODALITY_DIFFERS |
| 8 | Predicate and paraphrase | Identical normalised predicate → continue. Otherwise, any paraphrase or translation **candidate** stays UNRESOLVED(paraphrase-candidate) **until a person confirms it**. A similarity score never yields EQUIVALENT. | Any difference → UNRESOLVED |
| 9 | Polarity | Same → EQUIVALENT. Opposite: the same holder at a later time → SELF_REVISION; two narrations → CONFLICT; otherwise → TESTIMONY_DISAGREEMENT | CONFLICT if both are NARRATION, else TESTIMONY_DISAGREEMENT |

**Undecidable cases** return UNRESOLVED with a named reason, and they are shown to the person. Two examples:

- Case B: "I never saw a face" vs "Merrin sailed at noon". It is neither a negation nor the same predicate. It *weakens* the identification. The rule cannot compute that, and flags it.
- Case D: P3 vs P1.

**False merge (the rule prevents it):**

- Case B: s1.3 "Ada turned the drawer key twice" and s3.5x "Ada turned the key twice" are near-identical in wording but are two events. Step 4 gives DIFFERS(time): d1 18:00 vs d2 19:00.
- Case A2, the family-level version: twelve independent staff fill in the same form template, so all write "Carrier pallet received Bay 4, 15:40." A verbatim-overlap copy detector merges them into one family. Template-induced identity is not copying, and the lineage record (no "made from" edge) keeps them as twelve.
- Argdown's title-based equivalence classes would merge both pairs [INS `model.ts`].

**False split (the rule prevents it, if a person confirms):**

- Case A R8, a translation of R7, and R3, "The shipment came in this afternoon", carry no exact overlap with R1. A literal matcher puts them in new families, and turns one family into three.
- 0.2.0 *also* splits R3 from R1: R3's anchor is vague, and `compare` returns UNRELATED for a missing anchor [INS].

**The rule's cost:** every paraphrase confirmation is a human act. At manuscript scale that cost is unmeasured; see the experiment in [05](05-Evaluation-and-Paper.md).

## 5 · The time and visibility model

**Axes** (0.2.0 `OntRecord.Axis` has WORLD_VALIDITY, DISCLOSURE, ACQUISITION, REVISION and STORY [INS]):

| Axis | Literary | Analyst |
|---|---|---|
| Event time | story time (`TemporalNetwork`, `StoryDate`) | when it happened |
| Record time | when the manuscript revision or note was made | when the report was written |
| Disclosure position | reading order up to a cutoff | ingestion order for an analyst view |
| Acquisition | when a character received it (opportunity, receipt) | when an analyst or witness learned it |
| Revision | manuscript revision (`RevisionHistory`) | record version or correction |

**Permitted input for a view.** A view V = (audience, world, branch, cutoff, revision). A record r is permitted in V when all of these hold:

- visibility(r) is allowed for the audience;
- disclosure(r) ≤ cutoff;
- r belongs to that revision;
- r is compatible with the branch.

0.2.0 implements this for readers [INS: `OntologyStore.view`, which filters `Meta.Visibility.TEXT` unless the audience is AUTHOR; `Projection.project` digests visible inputs only, as documented in the H2 leak matrix].

**Derived artefacts** [PRO]:

- Every derived artefact (an index, summary, cache, question text or embedding) is a record whose lineage lists its inputs.
- It may enter view V only if **all** its inputs are permitted in V. This is taint propagation, and it reuses the lineage machinery.
- A summary built from author notes is therefore author-visible only, however innocuous its wording.

**Previous conversations:**

- Interview transcripts are author-visibility records.
- A previous *reading* may be shown to the author, but never enters a new first reading as evidence.
- 0.2.0 refuses to open the interview until the reading is sealed and presented (`AuthorInterview.open` → NOT_PRESENTED, SEAL_INVALID) [INS].

**Output leakage.** A question phrased with author-private knowledge leaks it, for example "Is Hask really Merrin?" asked before the text raises the name. The question generator must use only the reader view. This is checkable: hidden-material variants must produce byte-identical question inputs (the LIT-002 H2 method; R01's next experiment).

**The limits of claims about a pretrained model's independence.** A model's weights may already contain the published text, criticism of it, or the genre's conventions.

- The only defensible claim is: *the bytes given to the model contained only permitted inputs.*
- Nothing can be said about what the weights already contained.
- Server-side caches and shared state are excluded only because inference is local.
- "The model reads the chapter as a first-time reader would" is **not** claimable for a published or widely discussed work.

## 6 · Revision walkthrough

The sequence uses case B: r1 is the original; r2 moves the clue; r3 negates it; then a revocation and an erasure. 0.2.0 behaviour is [INS] from `Ledger.java` and `MIGRATION-AND-RECOVERY.md`; the rest is [PRO].

| Concern | r1 → r2 (move) | r2 → r3 (negation) | Revoke D2 | Erase an interview remark |
|---|---|---|---|---|
| Text change | s2.4–s2.6 move to scene 3 | s2.5's content is negated | none | none |
| Validity (story world) | unchanged: event time is the same | changed: Fenn saw the face | none | none |
| Evidence (premise π1) | MOVED | EDITED | — | — |
| Applicability | D2 → STALE (π1 is position-sensitive). D1 stays APPLIED. | D2 stays STALE | D2's applications withdrawn | dependents follow the policy: REFUSE, CASCADE or SUSPEND |
| Closure | D2 stays CLOSED | stays CLOSED | stays CLOSED | unchanged |
| Derived conclusions | first reader at k2 recomputed; sealed r1 readings untouched | X's identity reading flagged for review (temporal network: INCOMPLETE) | conclusions citing D2 flagged | conclusions citing the remark recomputed without it |
| Notice | **one** (APPLIED→STALE) | **0.2.0: none** (STALE→STALE). **Proposed: one**, keyed on the evidence transition | none needed: the author acted | notices quoting the remark are purged with it [INS] |
| Replay | `Ledger.fold` is deterministic; the notice key is digested, so there is no duplicate on replay [INS] | same | same | a new generation; sequences renumbered for ERASE [INS] |
| Correction vs revocation | — | — | revocation keeps D2 visibly withdrawn; undo restores it [INS] | — |
| Immutability vs deletion | — | — | — | **The tension.** Sealed readings and digests must not change, but erasure must remove content. Resolution: erasure rebuilds the journal generation (0.2.0, [INS]). Sealed *reader* artefacts are unaffected, because author material never enters them. Author-side artefacts derived after the remark was admitted are recomputed, never edited. **Never recreate erased material** from a summary, cache or notice. Backups are outside the library's claim [INS]. |

**Not covered by any inspected mechanism.** Erasing *influence*: a later question or summary phrased using the erased remark. The rule proposed in §5 (derived artefacts carry their inputs) is what would find them. It is unimplemented.

## 7 · Decision table: who or what decides

| Task | Deterministic check | Probabilistic reasoning | Optional model proposal | Human judgment |
|---|---|---|---|---|
| Exact copy | ✔ normalised hash | — | — | — |
| Lineage from records | ✔ cycle-safe walk; cycles flagged | — | — | confirms lineage claims (T-1) |
| Paraphrase and translation equivalence | — | — | ✔ ranked candidates | ✔ **required** to confirm |
| Referent identity ("Hask" = "Merrin") | text-established links only | — | ✔ may propose | ✔ (author or analyst) |
| Unknown dependence | — | ✔ scenario range (case A4) | — | chooses the structural assumption |
| Posterior, EVSI, regret | arithmetic checks, units | ✔ with stated inputs | — | supplies the inputs; **decides** |
| Interpretations of a gesture | — | **never** | ✔ may propose readings | author and reader; never scored as truth |
| Visibility and leakage | ✔ input-set filter; byte identity | — | — | — |
| Closure and reopening | — | — | — | ✔ **only** |
| Self-reinforcement | ✔ origin = SYSTEM excluded from family counts; re-ingested summaries flagged as cycles | — | — | — |

**Rules [PRO]:**

1. **Proposals stay proposals.** A model's output is a record with origin MODEL and status PROPOSED. It moves to CONFIRMED only through a confirming act by a named person, or through a deterministic check on a text span. *Another model run on the same input is not independent verification.*
2. **No silent promotion.** A PROPOSED item never appears as a fact in an assessment, a question or an export.
3. **Self-generated evidence is excluded.** Anything whose lineage reaches a SYSTEM or MODEL origin is excluded from support counts for claims the system made. LiteraryNLP's `Meta.Origin` already distinguishes SOURCE_EXTRACTION, SCRIPTED_FIXTURE and AUTHOR_DECISION [INS]. MODEL would be a new value.

## 8 · Mapping the pinned APIs to each interface

| Interface | Pinned types [INS] | Untouched under A? | Compatibility under C | Migration cost under C [EST, from line counts] | Rollback | No-extraction alternative |
|---|---|---|---|---|---|---|
| Records and digests | `contract.TypedDigest`, `CanonicalJson`, `DigestDomain` (6 files, 1,031 lines) | yes | package move → exported names change | low: no literary imports | façade re-exports for one release | stay |
| Journal | `journal.JournalStore`, `AppendRequest`, `Entry`, `Receipt`, purge (11 files, 1,602 lines) | yes | as above; `V1Migration` imports `interview.Decision` and must stay literary | low to medium | keep the 0.2.0 store format; it is a file format, not code | stay |
| Revision and decisions | `revision.Ledger`, `Premise`, `Topic`, `Alignment`, `RevisionHistory` (5 files, 1,298 lines) | **yes; the notice-key change is local** | `Premise` and `Alignment` take `span.ByteSpan`, `ItemSpan`, `TextItem` → need a generic anchor type | **medium to high**: anchors run through K5 alignment | façades; 0.1.0 reverse migration exists [INS] | stay |
| Ontology and inference | `ontology.Reasoner`, `IdentityGraph`, `TemporalNetwork`, `OntRecord`, `OntologyStore` (8 files, 1,954 lines) | **yes; the cycle fix is local** | `OntologyStore.View` takes `Scope.Audience`; `OntRecord` takes `ByteSpan` | medium | façades | stay |
| Author decisions | `interview.AuthorInterview` + `revision.Ledger` | yes | **must stay the sole authority.** A shared core may hold ledger mechanics, never a second decision store. | — | — | stay |
| Spans and anchors | `span.*` (8 files, 737 lines) | yes | would need splitting into a generic anchor and manuscript spans | medium | — | stay |

**Totals.** The candidate core is about **6,622 lines** in five packages, with **four coupling points**: ontology→scope, ontology→span, revision→span and journal→interview [INS: line counts via `git show`, import scan].

**Dependency direction.** If ever extracted, LiteraryNLP requires the core, and the core requires nothing from LiteraryNLP. It must not import `span` or `scope`.

**`consumer-v2`.** This example module requires the current exports [INS: `examples/consumer-v2/src/main/java/module-info.java` exists]. Under C it would need either new `requires` clauses or façade packages.

## 9 · Proposed immediate changes (inside LiteraryNLP; none made)

1. **Cycle-safe `Reasoner.origins`.**
   - Walk the attribution graph with a visited set.
   - Report every unit in a cycle as *circular*, not as an origin.
   - Add a test: a citation cycle with no external origin gives zero origins and one cycle flag.
   - Case A shows the defect [INS + R02].
2. **Key notices on the premise's evidence transition**, not only on the applicability transition. A material change while a decision is already STALE then reaches the author once (case B §B4).
3. **An import-boundary test.**
   - `ontology`, `revision`, `journal` and `contract` may import only each other, plus today's four coupling points.
   - Any new import of `source`, `text`, `cast`, `reading`, `provider`, `booknlp` or `cli` fails the build.
   - Cost: one test class. Benefit: it freezes extraction cost at today's level.

Changes 1 and 2 are correctness fixes. Change 3 is cheap insurance. None of them creates a library.

## 10 · Local feasibility on Java 25

**Measured by LIT-002** [DOC: `docs/lit-002/PERFORMANCE.md`, Apple M4 Max]:

- Ledger replay takes 0–1 ms at 100k words (27 records, 20 alignments) and ≤ 9 ms at 1M words (up to 400 alignments).
- Routine recomputation is superlinear: about 80× for 10× the words.
- Peak heap is about 16 GiB at 1M words.

**Not measured by anyone:** the ontology and `Reasoner` at scale, because nothing populates them from text.

**Growth** [EST, derived; not performance claims]:

| Quantity | Manuscript (≈100k words) | Multi-volume (≈1M words) | Growth | Feasible locally? |
|---|---|---|---|---|
| Lineage links | hundreds (quotation, relays, research notes) | thousands | linear in records | yes |
| Time slices (cutoffs) | about 20–100 scenes | about 500–1,000 | views are filters, not materialised copies | yes, if views stay lazy |
| Perspective records (holder × proposition, sparse) | about 10⁴ if each scene exposes about 5 holders to about 20 propositions | about 10⁵ | linear in scenes | yes |
| Nested beliefs, depth 2, **dense** | holders² × propositions ≈ 50² × 3·10³ ≈ 7.5·10⁶ | ≈ 10⁹ | quadratic in holders | **no**; must be sparse: only text-evidenced second-order records |
| Possible worlds from unresolved identities | 2ᵘ for u unresolved pairs, if enumerated | — | exponential | **no**; keep per-pair status and never enumerate (0.2.0 `IdentityGraph` is per pair [INS]) |
| Temporal network consistency | all-pairs paths O(n³): n ≈ 2·10³ events → about 10¹⁰ steps on full recompute | n ≈ 2·10⁴ → about 10¹³ | cubic | 100k: borderline; 1M: **no**. Needs incremental or per-component checks. `TemporalNetwork` already caps disjunctions (`maxAlternatives`) [INS]. |
| Branches (endings, drafts) | a few | tens | linear | yes |

**Conclusion** [EST]: local Java feasibility depends on keeping nested beliefs and worlds *sparse and unenumerated*. That is a design rule, not a library choice, and it holds under every option.
