# LIT-R01 regression inputs

These files are byte-for-byte copies of inputs from the frozen LIT-R01 research package
(`LIT-R01-Results`, produced 2026-12-23). They are used here as regression fixtures for the two R01
defects fixed in LIT-002A (D2 within-item moves, D3 gender from labels) and to reproduce the findings
handed to LIT-003. The package itself is not modified and its baseline results are not rewritten.

Provenance (from the package): invented for LIT-R01, public-development material, **ineligible for blind
scoring**. Author inputs are scripted and invented; they are not anyone's real answers. Their author had
read the LIT-002 sources, so the curation is not independent.

| File here | Source in the package | Used by |
| --- | --- | --- |
| `X2-Mr.book.json`, `X2-Mrs.book.json` | `05-Evaluation/results/inputs-sameid/` | `R01GenderAcceptanceTest` (X2-DQ) |
| `R04-A.book.json`, `R04-B.book.json` | `05-Evaluation/results/inputs-sameid/` | `R01GenderAcceptanceTest` (R04-X2) |
| `X3.book.json` | `05-Evaluation/results/inputs/` | `R01GenderAcceptanceTest` (X3-X1) |
| `R12-A.book.json`, `R12-B.book.json` | `05-Evaluation/results/inputs-sameid/` | `R01GenderAcceptanceTest` (R12-O6) |
| `R11.fixture.json` | `05-Evaluation/fixtures/R11.json` | `WithinItemMoveTest` (R11-O3, and R11-O6 as a known LIT-003 limitation) |
| `R01-A.book.json`, `R01-B.book.json` | `05-Evaluation/results/inputs-sameid/` | `R01FindingsForLit003Test` (R01-O1, same-name collision) |
| `R05-A.book.json` | `05-Evaluation/results/inputs-sameid/` | `R01FindingsForLit003Test` (R05-O2, reported speech) |

`SHA256SUMS` lists each file's hash; every value equals the package's own `SHA256SUMS` entry for the
source file.
