# LIT-002A traceability reconciliation

The full table is [TRACEABILITY.csv](TRACEABILITY.csv). It covers all 159 rows of the LIT-002 commission's requirements traceability (`07-Requirements-Traceability.csv`), with one added column, "Carried to".

The LIT-002 table, [docs/lit-002/TRACEABILITY.csv](../lit-002/TRACEABILITY.csv), is kept unchanged as the historical record.

## Totals

| Status | LIT-002 (92f845f) | LIT-002A (0.2.0) |
| --- | --- | --- |
| Passed | 76 | 77 |
| Partial | 7 | 7 |
| Failed | 0 | 0 |
| Deferred to LIT-003 | 31 | 30 |
| Deferred to LIT-004 … LIT-011 | 45 | 45 |
| **Total** | **159** | **159** |

## How a status is derived

`python3 -B scripts/lit002a/traceability.py <07-Requirements-Traceability.csv>` regenerates the table from the surefire reports of a full build. The build is `-Pburrtoken,onnx,eval`, with the ONNX model and the CoreNLP clone configured.

- A row is Passed only when every named test ran and passed.
- A skipped (assumption-gated) test leaves a row Unmeasured, never Passed.
- Rows with documentary evidence name the document and are marked `[review]`.

One report is left out: `.work/compat-consumer`. It is the compatibility probe of `scripts/consumer-check.sh`, which runs the unmodified 0.1.0 consumer sources against 0.2.0. Exactly one of its tests fails, by design, because of the documented F3 gender change, and `consumer-check.sh` itself requires that exact result.

## Changes from LIT-002

| ID | LIT-002 | LIT-002A | Why |
| --- | --- | --- | --- |
| API-01 | Partial | **Passed** | F1. Manifest extensions round-trip losslessly through the library, the CLI and the public API of the named-module consumer: `ManifestExtensionsTest`, `ManifestCliTest`, consumer-v2 `PublicApiTest`. |
| K5 | Passed | **Passed, corrected** | LIT-R01 D2 showed the LIT-002 status was wrong: its evidence moved text across items only. An intact move within the same item gave EDITED or SPLIT. Fixed in `fcfcc45`. `WithinItemMoveTest` adds within-item moves and their negative controls. The evidence text now says what LIT-002 had shown. |
| CLM-05 | Deferred to LIT-003 | **Partial**, carried to LIT-003 | F3 and LIT-R01 D3. The row is widened from honorific cues to honorific, occupational and status cues, as R01 asked. No label assigns gender, and only a cited pronoun counts: `HonorificPolicyTest`, `R01GenderAcceptanceTest`. Separate storage of self-description, another person's assertion and author declaration remains for LIT-003. |
| INT-06 | Partial | Partial, carried to LIT-003 | The evidence now records that closure holds only for a structurally identical topic aspect. A reworded aspect opens a new topic (LIT-R01 R11-O6), pinned by `WithinItemMoveTest#knownLimitationForLit003ARewordedAspectOpensANewTopic`. |

## Carried forward

| ID | Status | Carried to | What remains |
| --- | --- | --- | --- |
| CLM-04 | Partial | LIT-003 | impersonation, embodiment, reincarnation, shared body, joined minds, narrative parallel (Q04) |
| CLM-05 | Partial | LIT-003 | stored self-description, assertion and declaration; learned components |
| INT-06 | Partial | LIT-003 | paraphrase closure and the coaching filter |
| QA-01 | Partial | LIT-003 | the sealed confirmation set with an independent curator |
| K4 | Partial | LIT-003 | occurrence-level referent IDs for live readers (Q04) |
| H9 | Partial | LIT-004 | value measurement of questions (Q17) |
| B-05 | Partial | LIT-008 | author profiles and coaching |

The "Evidence or exception" column of each row gives the exact remainder.

## Claims not made

- U13 is not claimed in full: there is no sealed whole-work reading by a live reader.
- Live reading quality is not claimed.
- The bundled reading is a recording, and its author inputs are scripted.

Other LIT-R01 findings for LIT-003 are in [R01-FINDINGS.md](R01-FINDINGS.md):
- same-name identity collisions;
- reported speech read as narration;
- reworded closed discussions;
- places offered as person candidates;
- accent folding not shown by `cite`.
