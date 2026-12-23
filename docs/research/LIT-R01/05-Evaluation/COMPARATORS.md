# LIT-R01 comparator assignment (freeze 2)

This assignment was fixed after reading external source code and public documentation for capability mapping. It was fixed before any fixture was traced through an external system and before any LiteraryNLP run. Its hash is in `FREEZE-2.sha256`. Any change after the freeze is recorded separately as `COMPARATORS.v2.md`.

## Systems and evidence ceilings

| ID | System | Snapshot | Highest evidence label possible in R01 |
|---|---|---|---|
| LNP-010 | LiteraryNLP 0.1.0 released | commit b50bdfe (full SHA in PROTOCOL.md) | RUN |
| LNP-020 | LiteraryNLP 0.2.0 frozen candidate | commit 92f845f | RUN |
| KEN | Storymap / Kenning | 9d44000 | CODE (third-party execution not allowed) |
| REN | Renard | 897138c | CODE |
| QUI | Quillgon | f62532d | CODE |
| TRA | Trama | 8731022 | CODE; a manual trace of the regex logic is allowed |
| BNL | BookNLP (Python) | 3d900fc | CODE; RUN only through the sandboxed protocol in REPRODUCE.md |
| SCA | Scrivener Assistant | 4f51e44 | CODE |
| PLO | Plotiar | public docs retrieved 2026-12-23 | DOC |
| RDF | Readerfold | public docs retrieved 2026-12-23 | DOC |

## Rule

Each pair goes to both LiteraryNLP snapshots, plus the two external systems whose stated purpose fits the task best. A system with no feature for a task is scored as MISSING, with the evidence that shows the absence. It is not dropped from the comparison.

| Case | Task | External system 1 | External system 2 | Reason for choice |
|---|---|---|---|---|
| R01 | two people share a name | BNL | KEN | Both cluster names: BookNLP joins identical names, and Kenning reuses an id by name |
| R02 | mask or assumed name | REN | KEN | Renard builds an alias unification graph; Kenning has alias and Reveal records |
| R03 | witnessed vs told | QUI | PLO | Quillgon records learns and knows deltas; Plotiar's Knowledge has a How field |
| R04 | relay chain | PLO | QUI | Plotiar records Learned from; Quillgon records knowledge deltas |
| R05 | private vs public announcement | QUI | PLO | Both are knowledge-state models |
| R06 | chapter cutoffs and spoilers | KEN | PLO | Kenning's rosterBefore prefix filter; Plotiar's As of view |
| R07 | hidden author material | KEN | SCA | Kenning decides what reaches the model; Scrivener Assistant reads synopses and notes |
| R08 | clue order and fair play | QUI | KEN | Quillgon's simulated reader and fairness question; Kenning's reveals |
| R09 | memory frame vs present scene | TRA | PLO | Trama's flashback markers; Plotiar's place and time checks |
| R10 | promise kept or not | TRA | QUI | Trama's promise regex; Quillgon's obligations |
| R11 | author decision across revisions | PLO | KEN | Plotiar's rejection memory and Evidence lost; Kenning's staleness check |
| R12 | ambiguous gesture and a hidden reaction | RDF | QUI | Readerfold's persona readers; Quillgon's reader simulation |
| X1 | name swap of R10A | TRA | QUI | Same systems as R10 |
| X2 | Mr/Mrs honorific | BNL | REN | Both use honorific gender cues |
| X3 | repeated quote | KEN | TRA | Kenning checks quotes with text.includes; Trama cites line-level FTS hits |
| X4 | NFC/NFD | TRA | KEN | Trama's FTS5 remove_diacritics; Kenning's plain includes |
| X5–X7 | hidden notes, gaps and setting | KEN | SCA | Same systems as R07 |

## End-to-end traces

At least one case is traced end to end through each accessible primary repository:

| Repository | Case |
|---|---|
| Kenning | R06 |
| Renard | R02 |
| Quillgon | R08 |
| Trama | R10 |
| BookNLP | X2 |
| Scrivener Assistant | R07 |

StoryCanon has no licence. It is used only as source-level CODE evidence and is not a scored comparator.
