# About this copy of LIT-R02

This folder holds **all 19 files** of the LIT-R02 package, as accepted by the project lead on 2026-12-23. The complete original is preserved outside this repository; its hashes are in [`../MANIFESTS.md`](../MANIFESTS.md).

The package's manifest is renamed [`SHA256SUMS.accepted-package`](SHA256SUMS.accepted-package). It describes the accepted package, so after the edits below it no longer matches this folder exactly. The current hashes are in [`../DOCS-MANIFEST.sha256`](../DOCS-MANIFEST.sha256).

## Edits made after acceptance

Five files changed. The edits qualify one published finding, the "61%" error reduction from Mandel, Karvetski & Dhami 2018, with the study's scope. They also label one reference that readers of this repository cannot check. No conclusion, case, calculation or disposition changed.

| File | Change | Why |
|---|---|---|
| `00-Decision-Memo.md` | The 61% sentence now states the study's scope: one task, 50 early-career analysts, a computed benchmark, and a pooled estimate. To stay within the commission's 800-word limit (now 793 words), the closing list of package links was removed (navigation is in [`../README.md`](../README.md)), and one clause was shortened. | The unqualified figure overstated what the study shows |
| `01-Research-Synthesis.md` | The P-1 heading now limits the claim to the studies available. The S20 evidence gives the full scope: participants, task, benchmark, the 35% and 61% steps, and the authors' averaging caveat. The extrapolation is labelled [R02]. Two later S20 references (Q1 and Q6) now state the narrow result. | Same reason; and to separate published findings from extrapolation |
| `02-Architecture-Decision.md` | A quotation from the maintainers' wider workspace guidance is now labelled as internal and not checkable from this repository | Public readers cannot see that document |
| `05-Evaluation-and-Paper.md` | "the evidence that they do not improve accuracy" became "the controlled laboratory studies that found no accuracy gain from them" | It stated a general claim from four laboratory studies |
| `06-Sources.csv` | Row S20: locator (now with page numbers), supported claim and limitations | It records the scope of the 61% claim |

**Unchanged:** the 14 other files, including both frozen documents, every case, `calc/calc.py` with its output, and the decision matrix.

## How to check

```sh
cd docs/research/LIT-R02
shasum -a 256 -c SHA256SUMS.accepted-package
# expected: 14 OK, 5 FAILED (the five files above)

cd 03-Cases
shasum -a 256 -c 00-Frozen-Expectations.sha256 01-Shared-Concepts-v1.sha256   # 2 OK

cd calc && python3 -I calc.py | cmp - calc-output.txt && echo reproduced
```

On 2026-12-23 these checks gave the stated results: 14 OK and 5 FAILED, 2 OK, and byte-identical output. They were run by the same session that wrote the study, so they are not independent verification.

## Reading notes

- **Code paths and line numbers** refer to LiteraryNLP `92f845fdc0345d140db883fbbc33ceff91359213` (branch `lit-002-foundations`). That commit was unpublished at the time of writing.
- **The four cases** in `03-Cases/` are **analytical examples on invented material**. Their probabilities, costs and reliabilities are illustrations, not estimates.
- **The defects** R02 reports (F-09, F-10 and F-11 in [`../LIT-003-FINDINGS.md`](../LIT-003-FINDINGS.md)) were found by inspecting code. None was reproduced by running it.
