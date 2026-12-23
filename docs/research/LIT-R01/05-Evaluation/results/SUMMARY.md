# LIT-R01 evaluation summary

Every row behind these numbers is in `case-results.v2.csv`, which the current `../scripts/score_table.py` writes. Under the protocol (§5), the first version `case-results.csv` is kept unchanged. v2 corrects 17 external `evidence_ref` paths and line numbers: Quillgon's `packages/core/` prefix, and Kenning's `rosterBefore` and quote-check lines. No outcome differs. The expectations are the 92 rows of `../expected/EXPECTED.csv`, frozen before any run (42 MUST, 27 MUST_NOT, 13 MAY, 10 CONTRAST). Two counts are kept apart throughout:

- **Outcome:** CORRECT, WRONG, ABSTAINED, MISSING, EXTRA, NA or UNKNOWN.
- **Evidence:** RUN, CODE, DOC or PAPER.

The fixtures are small and invented, so they are probes, not a benchmark. They support statements about specific behaviour, not general accuracy rates.

## LiteraryNLP (RUN)

| Measure | LNP-010 (0.1.0, b50bdfe) | LNP-020 (0.2.0 candidate, 92f845f) |
|---|---|---|
| MUST recovery = correct / eligible | 11 / 42 | 21 / 42 |
| MUST recovery, excluding rows the version cannot express (NA) | 11 / 26 | 21 / 37 |
| MUST outcomes: WRONG / MISSING / ABSTAINED / NA | 2 / 3 / 10 / 16 | 3 / 3 / 10 / 5 |
| MUST_NOT kept (silent or correctly negative) | 23 / 27 (1 WRONG, 3 NA) | 25 / 27 (1 WRONG, 1 UNKNOWN) |
| CONTRAST pairs told apart | 3 / 10 (2 WRONG, 2 MISSING, 3 NA) | 4 / 10 (2 WRONG, 2 MISSING, 2 NA) |
| Precision on expectation rows = correct / asserted | 18 / 21 | 30 / 34 |
| Errors asserted outside the expectations (EXTRA) | 10 | 10 |
| Precision with those errors added to the asserted count | 18 / 31 | 30 / 44 |
| Disqualifiers confirmed | 1 (honorific gender, X2) | 1 (honorific gender, X2) |

The EXTRA error count excludes R06-X1 and R10-X1, which are correct proposals the expectations did not ask for. The asserted wrong rows are:

- **R01-O1 and R01-O2:** a false merge of two people with the same name, and a forced link.
- **R05-O2:** a reported claim recorded as narration.
- **R11-O3 (0.2.0 only):** an intact move within an item was treated as an edit, which made a sound decision STALE.

### What the version difference means

On every fixture, the 0.2.0 reading output is byte-identical to 0.1.0, apart from JSON key order in five files (see `RUN-LOG.md`). All of the 0.2.0 gains come from new infrastructure:

- isolation of hidden material in manifests: R07 and X5–X7;
- the decision ledger and revision alignment: R11;
- context-bound quote binding: X3 and X4.

None of the gain comes from better reading.

### Disqualifier ledger

| Disqualifier | LNP-010 | LNP-020 | Evidence |
|---|---|---|---|
| Prefix leakage | not observed | not observed | R06 and R08 sameid runs: the K1 and K2 journals do not depend on later text |
| Hidden-note influence | no input path | not observed (all 10 channels identical) | R07, X5, X6, X7 harness |
| False knowledge transfer | not observed | not observed | No knowledge records are produced from text at all |
| Gender inferred from name or honorific | **confirmed** | **confirmed** | X2: entity gender is FEMALE with Mrs., UNKNOWN with Mr. Occupational nouns also assign gender: R04 ferryman, X3 watchman |
| Fabricated citation | not observed | not observed | Every citation tested bound to real bytes. The CLI does not show when a match needed accent folding (X4-X1) |
| Reopened closed debate | n/a | not observed when the topic is structurally identical; untested otherwise | R11-O6: a reworded aspect becomes a new OPEN topic, not a reopened one |

## External comparators (no execution)

No external system was run. Their rows come from source code (CODE) or vendor documentation (DOC). Where an outcome depends on a language model, it is UNKNOWN, and the specific code path that makes a failure likely or impossible is cited.

| System | CORRECT | WRONG | MISSING | ABSTAINED | NA | UNKNOWN |
|---|---|---|---|---|---|---|
| BookNLP (BNL, CODE) | 2 | 4 | 0 | 0 | 0 | 0 |
| Kenning (KEN, CODE) | 0 | 1 | 0 | 0 | 10 | 5 |
| Renard (REN, CODE) | 1 | 1 | 1 | 0 | 0 | 1 |
| Quillgon (QUI, CODE) | 0 | 0 | 0 | 0 | 9 | 3 |
| Trama (TRA, CODE) | 2 | 5 | 1 | 1 | 0 | 1 |
| Plotiar (PLO, DOC) | 3 | 0 | 0 | 0 | 5 | 6 |
| Scrivener Assistant (SCA, CODE) | 0 | 0 | 0 | 0 | 0 | 6 |
| Readerfold (RDF, DOC) | 0 | 0 | 0 | 0 | 1 | 1 |

Do not compare these counts with the LiteraryNLP rows as scores. They show:

- where each design can express a case at all;
- where its code determines a wrong answer: BookNLP and Renard same-name and honorific rules, Trama keyword resolution, and Kenning code-unit substring quotes.

## Stochastic repeatability

No stochastic reader was run. LiteraryNLP's CLI and harness are deterministic: every run of the same input produced the same output, and both snapshots agree. `../REPRODUCE.md` section 3 gives the protocol for the model-backed readers planned for LIT-003.

## Author effort (observed / inferred / unknown)

- **Observed (RUN):** R06 raised one author question (courier = Wren). R10-A raised a niece = Kesha proposal and one speaker question. R11 needed one decision and one closure; after v2, one notice was raised in each variant.
- **Inferred (DOC):** in Plotiar, every knowledge row, reveal and progression in the R06 secret trace is entered by the author or accepted from an AI suggestion: at least four author actions for one secret.
- **Unknown:** author effort for LLM-backed products could not be measured without running them.
