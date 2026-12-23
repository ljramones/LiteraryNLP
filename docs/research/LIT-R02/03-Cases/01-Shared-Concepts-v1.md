# Shared concepts v1 · frozen after cases A–C, before case D

These are the concepts that cases A, B and C actually needed in common. They were extracted after A–C were solved and frozen before D was attempted. The SHA-256 is in `01-Shared-Concepts-v1.sha256`. Case D may not change this file. Any change goes into the [transfer change log](D-Transfer-Change-Log.md).

**Status.** Every concept here is *proposed* (derived in R02), not implemented, with one exception: where a LiteraryNLP 0.2.0 type already carries a concept, the type is named, and that mapping is *directly inspected* at 92f845f.

## Shared concepts

| ID | Concept | Definition | Used in | Nearest 0.2.0 type (inspected) |
|---|---|---|---|---|
| SC-01 | Record | An immutable stored item: ID, record time, content digest, the agent or instrument that produced it, and the records it was made from | A, B, C | `source.*` records; `ontology.OntRecord`; journal `Entry` |
| SC-02 | Lineage edge | "Record y was made from record x": copy, paraphrase, summary, translation, aggregation or derivation. A fact about production, not about support | A, C | `Unit.parentAttribution` (attribution only) |
| SC-03 | Attribution | What a record *says* its source is. It may disagree with lineage (case A's circular pair) | A, B | `Unit.parentAttribution`; `Mode` |
| SC-04 | Claim | (holder, proposition, polarity, modality, time anchor, scope), carried by a record. Identical wording from different holders gives distinct claims | A, B, C | `ontology.Proposition` and `Uptake` |
| SC-05 | Comparison | A decision on two claims: EQUIVALENT, CONFLICT, DIFFERS(modality \| time \| scope \| units), or UNRESOLVED. Undecidable cases stay UNRESOLVED | A, B, C | `Reasoner.compare` → `Comparison` |
| SC-06 | Origin observation | A record whose content comes from its producer's own perception or measurement | A, B, C | the end point of `Reasoner.origin` |
| SC-07 | Source family | The claims for one proposition whose lineage reaches the same origin observation. **Support counts families, not records.** A cycle is flagged and never becomes an origin. A shared upstream instrument is the family's origin. | A, B, C | `Reasoner.origins` (cycle defect noted in case A) |
| SC-08 | Times | Event time (in the world or story), record time, disclosure position (when an audience can access the record) and acquisition time (when a holder received it). A time correction is a new record. | A, B, C | `Axis` WORLD_VALIDITY, DISCLOSURE, ACQUISITION, REVISION, STORY; `TemporalNetwork` |
| SC-09 | Perspective status | For each holder and claim: opportunity → receipt → acceptance. Truth is tracked separately and never inferred from acceptance. | A, B | `Stage` chain ACCESS…AVAILABILITY, TRUTH |
| SC-10 | Revision act | A new record that corrects, retracts, negates or supersedes an earlier one. The earlier record is kept. | A, B, C | `revision.RevisionHistory`; journal |
| SC-11 | Dependent conclusion | A derived statement with explicit premises (record or claim IDs, plus whether each is position-sensitive). It is flagged when a premise changes, never silently rewritten. | B, C | `revision.Premise`, `Ledger` Evidence and Applicability |
| SC-12 | Interpretation set | One or more live readings of a record, kept side by side, each with its support. No forced resolution. | B (and C's hypotheses) | `ontology` assessments; LIT-003 scope |
| SC-13 | Closure | A human act that closes a topic. Only a human reopens it. The system may notify once per material change. | B, C | `Ledger` Discussion CLOSED/REOPENED |
| SC-14 | Erasure | Removal of content and its derived copies, with an optional content-free marker. Never reconstructed from derivatives. | B | `JournalStore.purge` MARKED/ERASE |

## Deliberately not shared

These were judged domain-specific after A–C.

| Concept | Domain | Why it was kept out |
|---|---|---|
| Priors, likelihood ratios, loss tables, EVSI, regret | analyst and engineering (A, C) | The literary author decides without costs or probabilities. Nothing in B used them. |
| Reading cutoff, first-time vs retrospective reader, endings as branches, author-private visibility | literary (B) | No analyst counterpart was needed in A or C |
| Gesture meaning, implicature (a lie vs a misleading truth) | literary (B) | Interpretation, not evidence aggregation |
| The author's decision as authoritative over the story | literary (B) | See D: authority does not transfer |
