# About this copy of LIT-R01

This folder is an **abbreviated** copy of the LIT-R01 research package. The original package has 999 files: 998 listed in its manifest, plus the manifest itself. It is preserved outside this repository; its hashes are in [`../MANIFESTS.md`](../MANIFESTS.md).

## What is here

This folder holds **35 authored files** from the package:

- the core reports, `00` to `04` and `06`;
- `05-Evaluation/`:
  - the protocol and comparator definitions, and both freezes;
  - the frozen expectations `expected/EXPECTED.csv`;
  - the 13 invented fixtures;
  - the six standard-library scripts;
  - the run log, the reproduction guide and the results summary;
  - the original (v1) and corrected (v2) scorecards.

It also holds the package's original manifest, renamed [`SHA256SUMS.original-package`](SHA256SUMS.original-package). It describes the **original** package, not this folder, so it is kept for reference and for verifying the preserved package.

## What is omitted: 963 generated files

| Original path | Files | What they are | How to obtain them |
|---|---|---|---|
| `05-Evaluation/results/inputs/` | 44 | Book JSON generated from the fixtures | Regenerate with `scripts/make_inputs.py`. All 44 reproduce byte-identically (below). |
| `05-Evaluation/results/inputs-sameid/` | 24 | The same inputs with `documentId` and `title` set to the case ID, for prefix-isolation runs | Regenerate with the transformation below. All 24 reproduce byte-identically. |
| `05-Evaluation/results/raw/` | 895 | Execution outputs from LiteraryNLP 0.1.0 and 0.2.0: 400 stdout and 400 stderr captures; 70 binary harness channel dumps (cache, diagnostics, export, ids and others); 15 text files (exit codes, projection digests); 10 files of two journal stores | The preserved original package only. These are raw execution outputs and are not committed. |

The package contains no compiled classes, JARs, external repositories or archives. The harness was compiled into a scratch folder outside it.

## Edits made in this copy

Four files differ from the original. The changes are privacy edits only; no finding, number, score or evidence reference changed.

| File | Change |
|---|---|
| `00-READ-ME-FIRST.md` | A person's first name became "the project lead" (twice). The name of the local endpoint-security product and the local folder became generic wording. |
| `01-Comparative-Review.md` | A person's first name became "the project lead" |
| `06-Decisions-and-LIT-003.md` | A person's first name became "the project lead" (four times, including a section heading) |
| `05-Evaluation/RUN-LOG.md` | The endpoint-security product's name and the local folder became generic wording |

The other 31 files are byte-identical to the original. To check:

```sh
cd docs/research/LIT-R01
shasum -a 256 -c --ignore-missing SHA256SUMS.original-package
# expected: 31 OK, 4 FAILED (the files above); the 963 omitted files are skipped
```

## Reproducibility addendum

`05-Evaluation/REPRODUCE.md` was written for the complete package. When working from this repository, note the following.

1. **Commits.**
   - 0.1.0 is `b50bdfe99de344a17f32518682a509f6cd6f7e4a`, which is published (tag `v0.1.0`).
   - The 0.2.0 candidate is `92f845fdc0345d140db883fbbc33ceff91359213` on the local branch `lit-002-foundations`. **At the time of writing it had not been published**, so §1 step 1 needs a clone that has that branch.
2. **Step 6 of §1 compares against `results/raw/`,** which is not in this copy. Use the preserved original package, after checking its ZIP hash against [`../MANIFESTS.md`](../MANIFESTS.md).
3. **`evidence_ref` cells** in both scorecards point to paths under `results/raw/` in the original package.
4. **Write generated files outside the repository,** for example under a temporary folder. Steps 3–5 of §1 write into `results/*-new` inside the package folder.
5. **The same-ID inputs** were made by this transformation, which no script in the package records:

   ```python
   # for each generated inputs/<CASE>-<VARIANT>.book.json used in a same-ID run
   obj = json.loads(text)
   obj["documentId"] = obj["title"] = "<CASE>"        # e.g. "R06" for R06-A and R06-B
   out = json.dumps(obj, ensure_ascii=False, indent=1) + "\n"   # same format as make_inputs.py
   ```

   It was applied to R01–R10 and R12 (variants A and B) and to X2-Mr and X2-Mrs.
6. **Requirements.**
   - JDK 25 and Python 3, standard library only.
   - For network denial: `sandbox-exec` on macOS, or `unshare -n` on Linux.
   - Nothing is downloaded.

### Checks performed on this copy

These were run by the same session that wrote the study, on 2026-12-23. They show the copy is consistent; they are **not independent verification**.

| Check | Command (from `05-Evaluation/`) | Result |
|---|---|---|
| Fixtures and expectations are well-formed | `python3 -I scripts/validate_fixtures.py .` | PASS: 24 R-variants, 8 control texts, 19 cases, 92 expectation rows |
| Inputs regenerate | `python3 -I scripts/make_inputs.py . <folder outside the repo>` | All 44 match the original manifest byte for byte |
| Same-ID inputs regenerate | The transformation above | All 24 match the original manifest byte for byte |
| Corrected scorecard regenerates | `python3 -I scripts/score_table.py . <file outside the repo>` | Byte-identical to `results/case-results.v2.csv` |
| Freezes intact | `shasum -a 256 -c FREEZE-1.sha256 FREEZE-2.sha256` | 17 of 17 OK |

**Not re-run here:** the LiteraryNLP executions themselves (§1 steps 2–6). Their outputs were reproduced deterministically during the original study (see `RUN-LOG.md`).
