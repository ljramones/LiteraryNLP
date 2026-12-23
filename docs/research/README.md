# Research: LIT-R01 and LIT-R02

This folder consolidates two research commissions that inform LiteraryNLP's direction after 0.1.0. They are **research documentation only**:

- no product code, build file, dependency or release changed;
- every change they recommend is a proposal, tracked in the [decision register](DECISION-REGISTER.md);
- the engineering findings for LIT-003 are collected in the [findings register](LIT-003-FINDINGS.md).

| Study | Question | Code examined | Outcome | In this repository |
|---|---|---|---|---|
| [LIT-R01](LIT-R01/00-READ-ME-FIRST.md) · Comparative literary intelligence and prior art | How does LiteraryNLP compare with literary-analysis products and research, and what should change before LIT-003? | 0.1.0 `b50bdfe` (this branch's base) and the 0.2.0 candidate `92f845f` | The isolation of the reading from author material is real and distinctive. The *reading itself* is the weak point. Two blockers before LIT-003. | Core reports, methodology, frozen fixtures and expectations, scripts, both scorecards. Generated outputs omitted ([manifests](MANIFESTS.md)). |
| [LIT-R02](LIT-R02/00-Decision-Memo.md) · Computational epistemology, sensemaking and decision support | Should LiteraryNLP eventually consume a general-purpose reasoning framework shared with analytic work? | 0.2.0 candidate `92f845f` | **No extraction now.** Keep reasoning inside LiteraryNLP; make three small changes in place (two defect fixes, one preventive test). | The complete package, with five documented edits ([manifests](MANIFESTS.md)) |

**Status.**

- **LIT-R02 was accepted by the project lead on 2026-12-23.**
- No acceptance of LIT-R01 is recorded in this change.
- Neither study's code recommendations have been implemented.

**Where the code paths point.** Both studies cite code at the commits named above. Paths such as `ontology/Reasoner.java` or `docs/lit-002/…` refer to `92f845f` (branch `lit-002-foundations`, unpublished at the time of writing), **not** to this branch.

## How to read every claim here

The two packages use different labels for evidence. This table maps both onto one vocabulary, which the two registers use.

| Class | Meaning | LIT-R01 label | LIT-R02 label |
|---|---|---|---|
| **EXECUTED** | LiteraryNLP code compiled from a pinned commit and run on invented fixtures, network denied, outputs kept | RUN | — (R02 ran no LiteraryNLP code; it ran only its own arithmetic script) |
| **INSPECTED** | Source code or documents read at a pinned commit or URL, **not executed** | CODE | [INS] |
| **VENDOR-DOC** | A third party's own product documentation, as retrieved on 2026-12-23 | DOC | [VEN] |
| **PUBLISHED** | A finding reported by a published study, within that study's scope | paper rows in `04-Sources-and-Rights.csv` | [STU] |
| **EXAMPLE** | An analytical worked example on invented material. It illustrates reasoning and measures nothing. | — | cases A–D, with illustrative numbers |
| **DERIVED** | Our own reasoning or extrapolation beyond what was executed, inspected or published | (in the assessment text) | [R02] |
| **PROPOSED** | A design or change that does not exist in code | proposals D1–D5 | [PRO] |
| **IMPLEMENTED** | A capability present in code at a pinned commit | CODE or RUN about existing behaviour | [INS] about existing types |
| **UNKNOWN** | Could not be determined | UNKNOWN | [UNK] |

**Five distinctions to keep in mind:**

1. **Inspected is not executed.** R01's RUN rows come from executing LiteraryNLP 0.1.0 and 0.2.0 on invented fixtures. R02's defects (cycle double counting, the missing notice, the false split) were found by **reading** code. They have not been reproduced by a run.
2. **Empirical findings are not analytical examples.**
   - *Empirical about the software:* R01's RUN results, which describe behaviour on invented fixtures, not on real manuscripts.
   - *Empirical about people:* only the published studies R02 cites, within their own scope.
   - *Analytical examples:* R02's four cases. Their probabilities and costs are invented illustrations, not estimates.
3. **Proposed is not implemented.** R02's architecture (glossary, comparison rule, visibility model, decision table) is **proposed**. What 0.2.0 already implements is named type by type in [`LIT-R02/02-Architecture-Decision.md`](LIT-R02/02-Architecture-Decision.md) §8.
4. **Published findings are not our extrapolations.** For example, the 61% figure is a published finding with a narrow scope (below). The conclusion that a shared framework should not be sold on "better reasoning" is our extrapolation.
5. **Same-session evaluation is not independent verification.**
   - One Claude Code session wrote both studies on the same day, wrote their fixtures and expectations, scored them, and ran the reproducibility checks recorded in [`LIT-R01/ABOUT-THIS-COPY.md`](LIT-R01/ABOUT-THIS-COPY.md#checks-performed-on-this-copy) and [`LIT-R02/ABOUT-THIS-COPY.md`](LIT-R02/ABOUT-THIS-COPY.md#how-to-check).
   - **None of this is independent verification.** Freezes and hashes prevent silent changes; they do not create independence.
   - The only independent evidence is external: published studies, W3C standards, and third-party code and documentation.

## Architectural conclusions (LIT-R02, accepted)

1. **Keep reasoning inside LiteraryNLP (option A).** Do not extract a shared library (option C), publish shared contracts (option B), or depend on external reasoning components (option D) now. [DERIVED from INSPECTED code, EXAMPLE cases and PUBLISHED studies]
2. **The smallest part worth sharing later** is the records and digests (`contract`), then the journal. A **W3C PROV-DM export of lineage** would be the first step if anyone needs exchange.
3. **What stays domain-specific:**
   - author authority and the interview;
   - reader audiences and cutoffs;
   - interpretation sets;
   - every probability, loss or value-of-information calculation.
4. **What would change the decision:**
   - a real second product committing to the contracts;
   - measured duplication of a contract across products;
   - a demanded exchange format;
   - the falsification experiment in [`LIT-R02/05-Evaluation-and-Paper.md`](LIT-R02/05-Evaluation-and-Paper.md) showing a gain over a ledger with a provenance column.
5. **An external service** is not justified for reasoning. It could be justified only for a multi-user provenance registry.
6. **Why.**
   - What transferred to a second domain (in one invented case) is already implemented. What that domain added, a literary reading does not use.
   - The bottleneck is reading from text, not reasoning. LIT-R01 found the same; the two studies are not independent.
   - Counting independent sources depends on recognising paraphrases and translations, which nothing does yet.
7. **Three proposed in-place changes** (not implemented):
   - cycle-safe `Reasoner.origins`;
   - one notice per material change;
   - an import-boundary test.

   See the [findings register](LIT-003-FINDINGS.md), F-09, F-10 and F-19.

### The 61% figure, qualified

R02 cites Mandel, Karvetski & Dhami (2018, *Judgment and Decision Making* 13(6):607–621, doi:10.1017/S1930297500006628). The study's scope:

| Aspect | What the study did |
|---|---|
| Participants | Fifty early-career UK intelligence analysts (mean experience about 14 months), randomly assigned to ACH training or a control |
| Task | **one** hypothetical task: four mutually exclusive hypotheses, 12 cues |
| Accuracy measure | Mean absolute error against posteriors computed with naïve Bayes from the task's own parameters. **Not** real-world outcomes. |
| Results | Coherentizing each analyst's judgments reduced error by 35% (0.23 → 0.15). Averaging the coherentized judgments of **all 50 analysts** reduced it by **61%** (→ 0.09). |
| The authors' own caveat | Most of the aggregation gain came from averaging, comparable to what averaging random responses produced |

So the 61% describes a statistically pooled estimate on one laboratory task. It says nothing direct about any individual analyst's judgment, about real outcomes, or about literary interpretation.

## What LIT-R01 found

| Finding | Class |
|---|---|
| Remembering an author while reading independently is not unique: Plotiar documents both. What no examined system does is keep author material *out of* the reading. LiteraryNLP 0.2.0 does, verified byte for byte across ten channels on invented fixtures. | VENDOR-DOC for competitors; EXECUTED for LiteraryNLP |
| On every fixture, the 0.2.0 reading output is byte-identical to 0.1.0's, apart from JSON key order in five files. MUST recovery: 21 of 42 for 0.2.0 vs 11 of 42 for 0.1.0, on small invented probes, not a benchmark. The gain came from infrastructure, not reading. | EXECUTED |
| Defects: within-item moves misaligned (blocker); gender inferred from honorifics and occupations (blocker); same-name people merged silently | EXECUTED |
| LIT-003 should proceed, with text-derived knowledge records as its first gate and an independently curated, sealed test set | DERIVED |

## Public claims

**R01's proposed defensible claim** (`LIT-R01/06-Decisions-and-LIT-003.md` §4, item 6), with the qualifications this consolidation adds in brackets:

> "LiteraryNLP reads a manuscript chapter by chapter without ever seeing the author's notes, synopses or decisions, and proves it byte for byte [on invented test fixtures, for 0.2.0 candidate `92f845f`]. Each author decision is tied to the exact passage it rests on and re-checked when the text changes [except that a paragraph moved within one item is misread as edited: F-01]. It runs offline in Java with no models [the core library; the optional `literarynlp-onnx` module uses a model the user supplies]."

This is a proposal. It has not been reviewed for publication.

**Not supported:**

- that remembering an author while reading independently is unique;
- that LiteraryNLP understands what characters know (it does not, from text);
- that it never infers gender from honorifics (false until F-02 is fixed);
- that it uses, or benefits from, a general reasoning framework;
- that structured analysis "improves judgment";
- any claim of novelty for the R02 design.

These documents have not been published. Their statements about third-party products rest on vendor documentation retrieved on 2026-12-23, or on source code read at pinned commits. No third-party product or code was run.

## Contents

| Path | What it is |
|---|---|
| [`DECISION-REGISTER.md`](DECISION-REGISTER.md) | Every recommendation from both studies: accepted, deferred or rejected by the research, and its project status |
| [`LIT-003-FINDINGS.md`](LIT-003-FINDINGS.md) | Consolidated engineering findings, with evidence class, proposed acceptance tests and LIT-003 gates |
| [`MANIFESTS.md`](MANIFESTS.md) | SHA-256 of the preserved original packages; what was committed, omitted or edited, and why; how to verify |
| [`DOCS-MANIFEST.sha256`](DOCS-MANIFEST.sha256) | Hashes of every file in this folder except itself |
| [`LIT-R01/`](LIT-R01/ABOUT-THIS-COPY.md) | R01 core reports (00–04, 06); `05-Evaluation/` with protocol, comparators, freezes, fixtures, expectations, scripts, run log, reproduction notes, and the original (v1) and corrected (v2) scorecards |
| [`LIT-R02/`](LIT-R02/ABOUT-THIS-COPY.md) | The complete R02 package: memo, synthesis, architecture, the four cases and their calculations, reader and analyst samples, evaluation, 70 sources, decision matrix |

## Licensing

- **The text, invented fixtures and scripts** were written for this project and fall under the repository's Apache License 2.0.
- **Nothing third-party is bundled:** no external code, papers, models or datasets. Third-party works are cited by stable link or DOI with short quotations only.
- **Rights.** The per-source rights are recorded in `LIT-R01/04-Sources-and-Rights.csv` and `LIT-R02/06-Sources.csv`.
- **Licence ambiguity.** TweetyProject's licence metadata conflicts (LGPL-3.0 in its README and source headers, GPL-3.0 in its `pom.xml`). That is one reason R02 rejects it as a dependency.
