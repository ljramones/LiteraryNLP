# Engineering findings register for LIT-003

This register consolidates every engineering finding from LIT-R01 and LIT-R02 that bears on LIT-003.

- **Nothing here is implemented.** No production code changed in this documentation branch.
- **Status** is *Open* unless a decision is recorded in the [decision register](DECISION-REGISTER.md).
- **Evidence classes** are defined in the [overview](README.md#how-to-read-every-claim-here).
- **Verification:** every finding was produced and checked by the same session that wrote the studies. None has been independently verified.

**Code references.** Component paths are under `literarynlp-core/src/main/java/org/dynamisengine/literarynlp/`.

- R01 findings name the behaviour at 0.1.0 `b50bdfe` and the 0.2.0 candidate `92f845f`.
- R02 findings name only `92f845f`.
- Line numbers are at those commits.

## A. Defects in existing behaviour

| ID | Finding | Component | Evidence class | Source and evidence IDs | Proposed severity | Proposed acceptance test | LIT-003 relevance |
|---|---|---|---|---|---|---|---|
| F-01 | A paragraph moved intact **within** one item aligns as EDITED (moved to the end) or SPLIT (moved to the start). A sound author decision becomes STALE and raises a notice. Existing MOVED tests only move text across items. | `revision.Alignment` (0.2.0) | **EXECUTED** (R01 harness on 0.2.0) plus an unscored diagnostic | R01 D2; R11-O3; `LIT-R01/05-Evaluation/RUN-LOG.md` §Diagnostic | **Blocker** for the claim that decisions survive revision (K5) | A premise paragraph moved within an item aligns as MOVED; a decision whose premise is not position-sensitive stays APPLIED, and no notice is raised | **Gate:** land or name as a known failure before model-reader work |
| F-02 | Entity gender depends on honorifics ("Mrs." gives FEMALE, "Mr." gives UNKNOWN). Occupational nouns (ferryman, watchman and others) assign gender by stereotype. | `cast.Lexicon`, `cast.CastAnalyzer` (0.1.0 and 0.2.0) | **EXECUTED** (disqualifier X2-DQ; R04-X2, X3-X1) and **INSPECTED** (`Lexicon.java:196-205`, `CastAnalyzer.java:368-382, 598-606`) | R01 D3 | **Blocker** for the product rule "never infer gender from names, honorifics or cultural stereotypes" | Mr./Mrs. and occupation control pairs give identical, UNKNOWN gender unless the text states it | **Gate:** sealed-set controls for honorific and occupation |
| F-03 | Two people with the same name are linked silently ("a second Ines Varro…" joins the first). The merged entity takes the second person's attributes. | `cast` (OTHER_SAME_NAME linking) | **EXECUTED** | R01 D1; R01-O1, O2, O6, R01-X2 | Enhancement | Same-name strangers stay distinct, or a question is raised; no attribute transfer | Same-name strangers in the sealed set |
| F-05 | Closure holds only for a structurally identical topic aspect. A reworded question opens a new OPEN topic. | `interview`, `revision.Topic` | **EXECUTED** | R01 D4; R11-O6; INT-06 | Medium | A reworded question on a closed topic is recognised as the same topic, or is flagged for confirmation | Needs the LIT-003 question producer; test there |
| F-06 | A reported claim in a speech complement is recorded as narration | `cast` and reading rules | **EXECUTED** | R01 D5; R04-X1, R05-O2 | Medium; superseded if the model reader handles stance | Speech-complement claims carry REPORTED stance, or abstain | Reported-speech complements in the sealed set |
| F-07 | CLI `cite` does not show when a match needed accent folding | `cli`, `QuoteLocator.Resolved.folded` | **EXECUTED** | R01 X4-X1 | Low | `cite` output marks folded matches | — |
| F-08 | Places and ships are offered as person candidates for "She" (Kettle Lane; Kessa, Meridian) | `cast.CastAnalyzer` | **EXECUTED** | R01 R01-X2, R09-X1 | Reading weakness | Non-person entities are not offered as pronoun antecedents for persons | Covered by reader quality gates |
| F-09 | `Reasoner.origin` stops at the first revisited unit, so in a citation cycle A→B→A, `origins()` returns **two** origins for content with no external origin. No test covers cycles. | `ontology.Reasoner` (`origin`, `origins`) at `92f845f` | **INSPECTED** (code and tests read; **not executed**) plus a DERIVED trace | R02 case A1; `LIT-R02/02-Architecture-Decision.md` §9 change 1 | Correctness | A cycle with no external origin gives zero origins and one cycle flag; a relay still gives one origin; two eyewitnesses still give two | **Gate:** fix before LIT-003 populates attributions, or every circular citation will count as corroboration |
| F-10 | Notices are emitted only on *applicability* transitions. A premise that is moved (APPLIED → STALE) and later negated (STALE → STALE) produces **no** notice for the negation, which is the more material change. | `revision.Ledger` lines 371–386 at `92f845f` | **INSPECTED** (not executed) plus a DERIVED walkthrough | R02 case B §B4; `LIT-R02/02-Architecture-Decision.md` §6 | Correctness | Move, then negate → two distinct notices; replaying the journal produces no duplicates; the closed topic stays closed | Relevant once LIT-003 interviews run over revisions |
| F-11 | `Reasoner.compare` returns UNRELATED when one side lacks a time anchor. Identical claims are split when one is undated. | `ontology.Reasoner.compare` at `92f845f` | **INSPECTED** (not executed) | R02 case A1; `LIT-R02/02-Architecture-Decision.md` §4 | Medium | Identical propositions, one undated → UNRESOLVED(time), never UNRELATED | Needed before source families are computed from text |

F-04 is a capability gap and appears in section B.

## B. Capability gaps

| ID | Gap | Evidence class | Source | Consequence | Proposal for LIT-003 |
|---|---|---|---|---|---|
| F-04 | No knowledge, testimony, reception or promise reading from text. The 0.2.0 reading output is byte-identical to 0.1.0's (except JSON key order in five files). MUST recovery rose from 11/42 to 21/42 entirely through infrastructure. | **EXECUTED** | R01 finding 2; `LIT-R01/05-Evaluation/results/SUMMARY.md` | Ontology types exist (`Uptake`, `Ground`, `Proposition`) but nothing populates them | **First gate:** text-derived `Uptake`, `Ground` and `Proposition`, scored per component on public invented fixtures, before interview ranking (R01 §5) |
| F-12 | No paraphrase or translation equivalence. Source-family counting depends on it: without it, a translation or paraphrase looks like an independent source. | **INSPECTED** plus **EXAMPLE** (R02 case A) | `LIT-R02/02-Architecture-Decision.md` §4 | Copies counted as corroboration (false split), or similar wording from different witnesses merged (false merge) | Model-proposed matches stay PROPOSED until a person confirms them; a similarity score never merges claims |
| F-13 | Unattributed copies and shared upstream sources (a common research note, a shared instrument) are not modelled. Origins come only from explicit attribution. | **INSPECTED** plus **EXAMPLE** (R02 cases A3, A4) | R02 case A | Support from many derived records cannot be bounded | The model reader emits "heard from" or "made from" for every attributed claim; unknown dependence is reported as a range, not a count |
| F-14 | Erasure removes records and listed derived copies, but not the *influence* of erased content on later artefacts (a question phrased using it, a summary) | **INSPECTED** (`JournalStore.purge`, `MIGRATION-AND-RECOVERY.md` at `92f845f`) plus **EXAMPLE** (R02 case B5) | `LIT-R02/02-Architecture-Decision.md` §§5–6 | Erased material could survive in derived text | Every derived artefact records its inputs, and artefacts derived after an erased record was admitted are recomputed, never edited |
| F-15 | A pretrained model reader can be certified only for the bytes it was given, not for what its weights already contain | **DERIVED** | `LIT-R02/02-Architecture-Decision.md` §5; `LIT-R01/05-Evaluation/REPRODUCE.md` §3 | "Reads as a first-time reader" is not claimable for published or widely discussed works | Hidden-material variants must yield byte-identical prompts (R07, X5–X7); claims limited to input isolation |

## C. Design constraints and documentation corrections

| ID | Item | Evidence class | Source | Recommendation |
|---|---|---|---|---|
| F-16 | Ontology types with no producer: ten `Stage`s, five `Axis` values and Transition carries | **DERIVED** from INSPECTED code | R01 06 §4 item 2; R02 01 §6 | Add no ontology types until LIT-003 shows a reader can populate the existing ones |
| F-17 | Dense nested beliefs (holders² × propositions) and enumerated identity worlds (2ᵘ) do not fit locally. Full temporal-network consistency is cubic in the number of events. | **DERIVED** estimates, **not measured** | `LIT-R02/02-Architecture-Decision.md` §10 | Keep nested beliefs sparse (text-evidenced only); never enumerate identity worlds; check temporal consistency incrementally. No performance claim without measurement. |
| F-18 | Traceability corrections: **K5** Passed → Partial until F-01 lands; **CLM-05** to cover honorific *and* occupational or status cues; **INT-06** to state that closure holds only for a structurally identical topic aspect | **EXECUTED** (evidence) / documentation change | R01 §6 | Documentation change on the release branch. **Not made here**: it belongs to the owner of `TRACEABILITY.csv`. |
| F-19 | Import-boundary test. The reasoning packages (`ontology`, `revision`, `journal`, `contract`) currently depend on manuscript packages at four points only: ontology→scope, ontology→span, revision→span, journal→interview (migration only). | **INSPECTED** (import scan at `92f845f`) | `LIT-R02/02-Architecture-Decision.md` §§2, 8–9 | Add one test that fails on any new import of `source`, `text`, `cast`, `reading`, `provider`, `booknlp` or `cli` into those packages. It is preventive, not a defect fix. |

## LIT-003 gates (combined recommendation of both studies)

1. **Before model-reader work:**
   - land F-01, F-02 and F-09, or carry them as named known failures;
   - F-03 if cheap.
2. **First acceptance gate:** text-derived knowledge records (F-04), scored per component.
3. **Provenance from the reader** (F-13), and **proposal-only equivalence** (F-12).
4. **Sealed set.** It must be curated independently of both studies' author. It should cover:
   - within-item moves;
   - reworded closed questions;
   - same-name strangers;
   - reported-speech complements;
   - honorific and occupation controls;
   - circular citations.

   The R01 fixtures and R02 cases are public development material, never blind tests.
5. **Reporting:**
   - outcome distributions over at least five runs;
   - a disqualifier in any run counts;
   - prompt byte-identity for hidden-material variants (F-15).
6. **Scoring:** readings scored for defensibility and preserved alternatives, never for agreement with one gold reading.
