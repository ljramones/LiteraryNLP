# LIT-R01 run log

All times are UTC on 2026-12-23. The host is an Apple-silicon Mac running macOS, with a Temurin 25.0.4 runtime and javac 25. The protocol was frozen first (`FREEZE-1.sha256`, 14:36:55Z); the comparator assignment was frozen second (`FREEZE-2.sha256`, 14:47:30Z), and every run below came after both freezes. Paths are given relative to this folder or to the research directory.

## Build (no Maven, no shared repositories)

| Snapshot | Source | Command | Result |
|---|---|---|---|
| LNP-010 | `git archive b50bdfe99de344a17f32518682a509f6cd6f7e4a`, literarynlp-core main sources (74 files) | `javac --release 25 -encoding UTF-8 -d classes @sources` | exit 0; 147 classes |
| LNP-020 | `git archive 92f845fdc0345d140db883fbbc33ceff91359213`, literarynlp-core main sources (146 files) | same | exit 0; 346 classes |

Resources were copied beside the classes. Nothing was written to `~/.m2` or any shared cache, and no build ran in a shared tree.

## Inputs

`scripts/make_inputs.py` turned the frozen fixtures into 44 files in `results/inputs/`. It copies paragraph ids and texts byte for byte and never reads `expected/`. Two mappings were needed. Both are recorded here, and neither changes text:

- **R07 hidden material.** The fixture role `prior-author-explanation` became manifest role `note`. The synopsis became the private synopsis of the prose item it is attached to.
- **X7 setting.** The fixture's canonical character "Ines Varro" with alias "Ines" became `literarynlp.setting.v1` `approvedAliases: [{alias: Ines, canonical: Ines Varro}]`.

## Runs

| Run | Window (UTC) | What | Isolation | Outcome |
|---|---|---|---|---|
| aborted-1 | 14:49:36–14:49:43 | `scripts/run_cli.sh`, first attempt | macOS `sandbox-exec` with `(deny network*)` | Ran 2 commands per snapshot (R01-A analyze and first-reading), then stopped at the first `retrospective`: bash 3.2 treats an empty array as unbound under `set -u`. The partial outputs are kept in `results/raw/aborted-1/` and are not scored. |
| LNP-010 | 14:49:52–14:50:06 | `run_cli.sh`, fixed: analyze, first-reading, retrospective, check and questions for 33 books (165), plus retrospective, check and questions for X7 without its setting (3) | network denied | 168 commands, all exit 0 |
| LNP-020 | 14:50:06–14:50:19 | same | network denied | 168 commands, all exit 0 |
| LNP-0x0-sameid | about 14:51 | first-reading only, for books whose A/B pair must be compared byte for byte, with one documentId per case | network denied | 24 + 24 commands, all exit 0 |
| LNP-020-harness | about 14:53 | `scripts/LitR01Harness.java` in one JVM: R07, X5, X6, X7 (FirstReadingRun channels), X3, X4 (QuoteBinder), R11 A and B (Alignment and Ledger with JournalStore) | no network use in code; writes only to its own new folder | The first launch failed to compile (a `Json.parseArray` call that does not exist) before creating any output. The fixed harness ran once. |
| cite-runs | about 15:03 | CLI `cite` for the X3 and X4 queries, both snapshots | run in the session scratchpad, then copied | 12 calls: 6 per snapshot, including the `cite2b` rerun. `cite2` passed `--occurrence 2` as one joined argument (zsh does not split words), so it was rerun as `cite2b` with separate arguments. Both records are kept. |

**Why sameid.** In the first run each variant had its own documentId (`R06A`, `R06B`), and the documentId enters `prefixRevision` and the journal digests. Comparing A with B in that run therefore tests the harness, not the product. The sameid run removes that confound. The LNP-010 and LNP-020 outputs are not overwritten.

**Version comparison.** 163 of the 168 CLI outputs are byte-identical between LNP-010 and LNP-020. The other five (`questions` for R06-A, R06-B, R10-B, X1, X6) differ only in JSON key order (0.2.0 writes canonical sorted keys). The text reading of 0.2.0 is therefore the same as 0.1.0 on every fixture.

## Scoring

- **v1.** `scripts/score_table.py` wrote `results/case-results.csv` in the scratchpad; it was copied into this folder at 15:03Z.
- **Why a v2 exists.** While writing the review, re-reading the pinned sources showed wrong paths and lines in some external `evidence_ref` cells:
  - Quillgon's sources live under `packages/core/src/`.
  - Kenning's `rosterBefore` starts at line 32, and its quote checks are at lines 152, 167 and 177.
- **v2.** The script was corrected and wrote `results/case-results.v2.csv`. Seventeen rows differ, all in `evidence_ref`; no outcome, evidence type or note changed. v1 is kept as the protocol requires.

## Diagnostic (not scored)

`scratch/Diag.java` sits outside the deliverable. It ran `Alignment.align` and `Alignment.relocate` on the R11 premise moved to the end, moved to the start, and with an insertion before it (as a control):

| Case | align | relocate |
|---|---|---|
| Moved to the end | EDITED (token-diff, beforeMatches=true, afterMatches=false, 21/22 retained) | MOVED |
| Moved to the start | SPLIT ("a paragraph break now divides the anchor") | MOVED |
| Insertion before | SHIFTED | MOVED |

## Not run

- **External systems.** No external system was executed; their rows are CODE or DOC evidence (see `COMPARATORS.md`).
- **BookNLP.** The matched BookNLP run was not performed. The pinned environment exists outside the research directory, but running it would read shared model caches and could write to them, and it would add heavy CPU load while Session 1 runs performance work. `REPRODUCE.md` gives the operator protocol.
- **Stochastic readers.** None were run.

## Deviations from PROTOCOL.md §5

- **Locale.** `java` was launched without an explicit `-Duser.language=en`. The JVM default was already `user.language=en` (`user.country=CA`), so no output depends on the difference. No case needed a locale check.
- **Input generation.** The derived inputs were made by `scripts/make_inputs.py`, not by the harness. The transformation is listed above, under Inputs.

## Environment incidents

- **Endpoint security.** Local endpoint-security software (ransomware protection) blocked several first-time processes that wrote into the research directory. These included the very first `mkdir`, which caused the setup incident recorded in the progress notes. Blocked writes were retried with the editor tool or in the scratchpad. No result depends on a blocked write.
- **Scope.** No checkout, fetch, branch change, build in a shared tree, or write to a shared cache was made.
