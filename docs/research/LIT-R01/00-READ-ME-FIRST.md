# LIT-R01 · Read me first

This is the research package for commission LIT-R01, "Comparative literary intelligence and prior art", produced by Session 2 on 2026-12-23. It is research only. No product code, dependency, roadmap, branch or release was changed.

**Baselines.** Each commit was verified with `git cat-file` and extracted with `git archive` by full SHA:

- Released 0.1.0: `b50bdfe99de344a17f32518682a509f6cd6f7e4a`
- Frozen 0.2.0 candidate (LIT-002 handoff): `92f845fdc0345d140db883fbbc33ceff91359213`
- Planned 1.0: the Deferred rows of the pinned `TRACEABILITY.csv`. No 1.0 master specification, accepted-decisions file or CLAUDE-LIT-003.md was available.

## Contents

| File | What it holds |
|---|---|
| `01-Comparative-Review.md` | The decisive question; repository traces with pinned links; Plotiar secret trace; products; papers and datasets; LIT-002 inquiry rows |
| `02-Capabilities.csv` | 32 capabilities: 0.1.0, 0.2.0 and planned 1.0 against 12 external systems |
| `03-Architecture-Crosswalk.md` | External schemas mapped to Java types; one invented assertion from source to revised edition; every listed distinction |
| `04-Sources-and-Rights.csv` | Every source id, URL, pinned commit, retrieval time, and licence for code, text, labels and weights |
| `05-Evaluation/` | Frozen protocol and fixtures (FREEZE-1), comparator choice (FREEZE-2), scripts, raw outputs, `results/case-results.v2.csv`, `results/SUMMARY.md`, `RUN-LOG.md`, `REPRODUCE.md` |
| `06-Decisions-and-LIT-003.md` | Honest assessment and falsifier; dispositions; three changes; answers to Q1–Q7; LIT-003 recommendation; items flagged for the project lead |

## Findings

1. **The belief tested is false as a market claim.** The belief: an assistant that remembers years of collaboration yet reads a revision independently is uncommon. Plotiar ships both durable author memory and chapter-limited reading for $5–12 a month (DOC). Quillgon, Kenning and StoryCanon combine them in code. What none of them do is keep author material *out of* the reading. LiteraryNLP 0.2.0 does, verified byte for byte across ten channels (RUN).
2. **The reading is the weak point.** The 0.2.0 reading output is identical to 0.1.0 on every fixture. MUST recovery is 21 of 42 for 0.2.0 and 11 of 42 for 0.1.0; all of the gain comes from infrastructure. There is no knowledge, testimony, reception or promise reading from text. Two people with the same name are merged.
3. **The K5 "Passed" row is contradicted.** A paragraph moved intact *within* a chapter aligns as EDITED or SPLIT, so a sound author decision goes stale (R11-O3). All existing MOVED tests move text across items.
4. **Gender is inferred from honorifics and occupations.** "Mrs." gives FEMALE, and "ferryman" or "watchman" gives MALE (X2, R04, X3). CLM-05 records only the honorific half.
5. **Closure depends on a canonical topic aspect.** A reworded question opens a new topic (R11-O6, INT-06).

**Recommended changes:**

- D2: within-item moves align as MOVED. Blocker.
- D3: remove honorific and occupational gender cues. Blocker.
- D1: never merge two people with the same name silently. Enhancement.

**Recommendation for LIT-003:** proceed, with text-derived knowledge records as the first gate and an independently curated sealed set.

## Execution and evidence

**RUN (performed):**

- Two `javac` builds.
- 336 CLI commands (168 per snapshot).
- 48 shared-documentId first-reading runs.
- One harness JVM for 0.2.0 (manifests, QuoteBinder, Alignment, Ledger).
- 12 `cite` calls.
- One unscored alignment diagnostic.

All CLI runs had network access denied.

**Not run:**

- No external system was executed. BookNLP, Renard, Kenning, Quillgon, Trama, StoryCanon and Scrivener Assistant were compared from pinned source code (CODE). Plotiar, Novelcrafter, REMU, Readerfold and ProWritingAid were compared from public documentation (DOC).
- No model, corpus or dataset was downloaded.
- The matched BookNLP run is left as an operator protocol.

Outcome and evidence type are separate columns throughout.

**Unresolved:**

- KBF-QA availability.
- MEI code.
- Licences for EvolvTrip and PDNC (none stated).
- Novelcrafter knowledge features (help pages not retrieved).
- Plotiar's handling of overlapping stance rows.
- The behaviour of every LLM-mediated external system (UNKNOWN).

## Scope and exposure

**Compliance with the commission:**

- Only committed objects were read; Session 1's checkout was not used.
- No checkout, fetch, branch change, build in a shared tree, write to `~/.m2` or model cache, or untrusted third-party execution.
- Six public repositories were cloned read-only (depth 1, no submodules or hooks) beside the LiteraryNLP checkout, at the project lead's direction.
- **One incident.** At setup, a `mkdir` in the research directory was blocked (later traced to local endpoint-security software). The following commands then ran in the shared worktree, so the pinned archives were extracted there, in four new untracked folders. Those folders were removed within a minute. No tracked file was modified, and `git status` was clean afterwards.

**Exposure:**

- The author of this package read the LIT-002 documentation and source before writing the fixtures, and wrote the expectations. Curation is not independent.
- Every fixture is invented.
- No LIT-003 sealed material, blind label or answer key was opened.
- Everything here is public-development material and ineligible for blind scoring.
