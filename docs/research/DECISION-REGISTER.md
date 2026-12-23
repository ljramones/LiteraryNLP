# Research decision register: LIT-R01 and LIT-R02

This register lists every recommendation the two studies made. Each row records two things, kept apart:

- **Research disposition:** what the study recommended. *Accepted* means adopt, retain or use; *Deferred* means wait for a named trigger; *Rejected* means do not adopt.
- **Project status:** what the project has decided. A recommendation is not a decision.

| Project status | Meaning |
|---|---|
| **Accepted** | The project lead accepted the research disposition, whatever it is (see the note below). An accepted *Deferred* row stays deferred; an accepted *Rejected* row is not adopted. |
| **Accepted; implementation not authorised** | Accepted as direction, but any code change needs a separate decision |
| **Pending** | No project decision recorded |

## How LIT-R02's acceptance is read here: needs the project lead's confirmation

On 2026-12-23 the project lead wrote "LIT-R02 is accepted". The same instruction said "No implementation of LIT-R02 recommendations". This register reads that as follows:

- **Accepted:** R02's architectural conclusion (option A) and its deferrals and rejections. These change no code.
- **Not decided:** R02's three code changes (R02-02, R02-04 and R02-07). They are left as **Pending**. That matches R02's own "one next decision": approve them, or log them as named known limits, before LIT-003 populates the ontology.

**The project lead should confirm or correct this reading.**

**LIT-R01.** No acceptance of LIT-R01 is recorded in the instructions for this consolidation. **Every LIT-R01 row is Pending.**

**Finding IDs (F-nn)** refer to the [engineering findings register](LIT-003-FINDINGS.md).

## LIT-R02 recommendations

Sources: `LIT-R02/00-Decision-Memo.md`, `LIT-R02/02-Architecture-Decision.md` §§1 and 9, and `LIT-R02/07-Decision-Matrix.csv`.

| ID | Recommendation | Research disposition | Project status | Trigger, condition or note |
|---|---|---|---|---|
| R02-01 | **Option A:** keep `contract`, `journal`, `revision` and `ontology` inside LiteraryNLP; extract nothing | Accepted | **Accepted** | Revisit on any trigger in R02-19 |
| R02-02 | Make `Reasoner.origins` cycle-safe and add a cycle test (F-09) | Accepted ("adopt: fix in place") | **Pending** | R02 treats it as due before LIT-003 populates attributions |
| R02-03 | Keep the perspective types (`Stage` chain, `Reasoner.assess`); add no types until LIT-003 | Accepted (keep) | **Accepted** | Agrees with R01 §4 item 2 |
| R02-04 | Key notices on the premise's evidence transition, not only on applicability (F-10) | Accepted ("adopt") | **Pending** | — |
| R02-05 | Change the claim-comparison rule: a missing anchor gives UNRESOLVED, not UNRELATED (F-11) | Deferred | **Accepted** | When LIT-003 needs it |
| R02-06 | Keep MARKED/ERASE purge; later record the inputs of derived artefacts (F-14) | Deferred (the extension) | **Accepted** | "Later"; R02 names no trigger |
| R02-07 | An import-boundary test for the reasoning packages (F-19) | Accepted ("adopt") | **Pending** | — |
| R02-08 | **Option B:** publish shared contracts and schemas | Deferred | **Accepted** | Until a real second consumer exists |
| R02-09 | **B-lite:** a W3C PROV-DM export of lineage | Deferred | **Accepted** | First step if exchange is demanded |
| R02-10 | **Option C:** extract an embedded library (about 6,622 lines) | Rejected now | **Accepted** | Reconsider on a second consumer or measured duplication |
| R02-11 | Decision analysis (EVSI, regret) in a shared core | Rejected | **Accepted** | Analyst-side only; no literary counterpart |
| R02-12 | TweetyProject as a dependency | Rejected | **Accepted** | Licence metadata conflicts (GPL-3.0 vs LGPL-3.0). It might serve as a test oracle. |
| R02-13 | ProvToolbox for lineage serialisation | Deferred | **Accepted** | Candidate for B-lite |
| R02-14 | pgmpy for probabilistic inference | Rejected | **Accepted** | A Python process breaks the single offline JVM; the case arithmetic is about 100 lines |
| R02-15 | Argdown argument mapping | Rejected (design lesson only) | **Accepted** | It treats statements with the same title as the same claim, which merges identical wording from different witnesses |
| R02-16 | An external reasoning service | Rejected | **Accepted** | Reconsider only for a multi-user provenance registry |
| R02-17 | An imposed structured analytic workflow (ACH-style matrix) | Rejected (keep the challenge step) | **Accepted** | Rests on four laboratory studies [S20–S23]; see the qualified 61% figure in the [overview](README.md#the-61-figure-qualified) |
| R02-18 | LIT-003 reader requirements: "heard from" provenance for every attributed claim (F-13); model-proposed equivalence only as proposals (F-12); score readings for defensibility, not truth | Accepted | **Accepted; implementation not authorised** | They belong to LIT-003's design |
| R02-19 | Extraction triggers: a real second consumer; measured duplication; a demanded exchange; the result of the falsification experiment | Accepted | **Accepted** | The experiment is in `LIT-R02/05-Evaluation-and-Paper.md`. It has not been run. |

## LIT-R01 recommendations

Sources: `LIT-R01/06-Decisions-and-LIT-003.md` §§2, 3, 5 and 6.

### Recommended changes

| ID | Recommendation | Research disposition | Project status | Note |
|---|---|---|---|---|
| R01-D2 | Within-item moves align as MOVED (F-01) | Accepted, **blocker** | **Pending** | Blocks the claim that decisions survive revision (K5) |
| R01-D3 | Remove honorific and occupational gender cues (F-02) | Accepted, **blocker** | **Pending** | R01 leaves it to the project lead whether this lands before LIT-003. Compatibility: more UNKNOWN genders; characterisation fixtures may need regeneration. |
| R01-D1 | Do not merge same-name people silently (F-03) | Accepted, enhancement | **Pending** | "If cheap" before LIT-003 |
| R01-D4 | Canonicalise topic aspects (F-05) | Deferred | **Pending** | Needs the LIT-003 question producer |
| R01-D5 | REPORTED stance for speech complements (F-06) | Deferred | **Pending** | Superseded if the LIT-003 reader handles stance |
| R01-T1 | TRACEABILITY corrections: K5 Passed → Partial; widen CLM-05; qualify INT-06 (F-18) | Accepted | **Pending** | Belongs to the owner of `TRACEABILITY.csv` on the release branch. Not changed here. |
| R01-T2 | CLI `cite` shows accent-folded matches (F-07) | Accepted (small) | **Pending** | — |
| R01-T3 | Stop offering places and ships as person candidates (F-08) | Deferred | **Pending** | A reading weakness for LIT-003 |

### LIT-003 terms (R01 §5)

| ID | Recommendation | Research disposition | Project status |
|---|---|---|---|
| R01-L1 | Land D2 and D3 (and D1 if cheap), or carry them as named known failures, before model-reader work | Accepted | **Pending** |
| R01-L2 | First gate: text-derived `Uptake`, `Ground` and `Proposition`, scored per component, before interview ranking or coaching (F-04) | Accepted | **Pending** |
| R01-L3 | A sealed set curated independently of the studies' author | Accepted | **Pending** |
| R01-L4 | Public regression data: OmniToM (MIT) and LitBank (CC BY 4.0). Not EvolvTrip labels; not PDNC gender fields. | Accepted | **Pending** |
| R01-L5 | Stochastic reporting: outcome distributions; a disqualifier in any run counts | Accepted | **Pending** |

### Dispositions of prior art (R01 §2)

| ID | Source and idea | Research disposition | R01 wording | Project status |
|---|---|---|---|---|
| R01-P01 | Plotiar: knowledge rows (stance, how, learned from) | Accepted (no change) | Retain current design: the gap is population, not types | **Pending** |
| R01-P02 | Plotiar: author-planned reveal vs observed disclosure | Accepted (later) | Implement independently, app layer, author view only | **Pending** |
| R01-P03 | Plotiar: rejection remembered until the passage is rewritten | Accepted (no change) | Retain current design | **Pending** |
| R01-P04 | Plotiar: As-of and Secrets views | Deferred | LIT-005 author view | **Pending** |
| R01-P05 | Quillgon: two-sided twist scoring | Accepted (evaluation) | Use for evaluation, with the reveal kept out of the reader | **Pending** |
| R01-P06 | Quillgon: typed obligations | Deferred | LIT-004 or later | **Pending** |
| R01-P07 | Quillgon: monotone knowledge | Rejected | Forgetting and false belief are real | **Pending** |
| R01-P08 | Kenning: prefix filter before the model call | Accepted (no change) | Retain current design: LiteraryNLP's isolation is stricter | **Pending** |
| R01-P09 | Kenning: substring quote check | Rejected | It splits graphemes | **Pending** |
| R01-P10 | Kenning: reveal display record | Deferred | App presentation | **Pending** |
| R01-P11 | Renard: dynamic windowed graphs | Deferred | App; ideas only (GPL-3.0) | **Pending** |
| R01-P12 | Renard, BookNLP: honorific gender priors; identical-name clustering | Rejected | Breaks the product frame | **Pending** |
| R01-P13 | BookNLP: matched baseline run | Accepted (evaluation) | Operator protocol in `REPRODUCE.md` §2; not run | **Pending** |
| R01-P14 | Trama: keyword promise resolution | Rejected | Wrong on R10 and X1 | **Pending** |
| R01-P15 | Trama: citation discipline; run-to-run diff | Accepted (no change) | Retain current design | **Pending** |
| R01-P16 | StoryCanon: prefix filter; forget with reason | Rejected | No licence; ideas already covered | **Pending** |
| R01-P17 | Scrivener Assistant: binder UUID → item key; synopsis and notes → private roles | Accepted | Implement independently as an adapter outside the core; never write inside the `.scriv` bundle | **Pending** |
| R01-P18 | W3C selectors, Hypothesis fuzzy anchoring: fall back from position to context | Accepted | Implement independently (D2) | **Pending** |
| R01-P19 | OmniToM: seven-dimension belief annotation | Accepted (evaluation) | Coverage checklist (MIT; public, so never sealed) | **Pending** |
| R01-P20 | LitBank: coreference and entities | Accepted (evaluation) | Regression set (CC BY 4.0) | **Pending** |
| R01-P21 | PDNC: quotation attribution | Deferred | No licence; gender metadata must be stripped | **Pending** |
| R01-P22 | EvolvTrip: dynamic ToM triples | Rejected | No licence; leakage | **Pending** |
| R01-P23 | ReverieMem / KBF-QA: recall-plus-refusal metric | Accepted (evaluation) | Metric design only; data unavailable | **Pending** |
| R01-P24 | TimeChara: error taxonomy | Accepted (evaluation) | Taxonomy only | **Pending** |
| R01-P25 | MEI: author-supplied cast | Accepted (no change) | Retain current design (`Setting.approvedAliases`) | **Pending** |
| R01-P26 | REMU, Readerfold, PWA, Novelcrafter: cloud whole-manuscript readers | Rejected | Excluded as dependencies: manuscript exposure, no isolation | **Pending** |

## Open decisions for the project lead

1. **Confirm or correct the reading of LIT-R02's acceptance** above.
2. **Decide the pre-LIT-003 fixes.** Approve them, or log them as named known limits: F-01, F-02 and F-09 (gates), then F-10 and F-19; F-03 if cheap.
3. **Decide whether LIT-R01's dispositions are accepted.**
4. **Route the TRACEABILITY corrections** (F-18) to the owner of the release branch.
5. **Name an independent curator for the LIT-003 sealed set.**
6. **Decide whether and when to merge this documentation branch.** Nothing has been pushed or merged.
