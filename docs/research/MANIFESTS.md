# Manifests, provenance and verification

## The preserved original packages

The complete research packages are **not committed**. They are preserved, unmodified, as local archives kept by the project lead outside this repository. These are their full SHA-256 values:

| Package | Contents | SHA-256 |
|---|---|---|
| `LIT-R01-Results.zip` | 999 files: 35 authored, 963 generated, plus the manifest | `279c291e7470283058ac92a7c81880fd79501ae068475eb16f99cef0c52523b2` |
| LIT-R01 `SHA256SUMS`, inside that archive | Manifest of 998 files | `6a2146ae2e3e246dc6d4ef3c68ed2d1fd947ee48e9583502997d678afb355912` |
| `LIT-R02-Results.zip` | 20 files: 19, plus the manifest | `0cdc9d259210864826615974d69b3153a8cbca973b9137e84359e23254063da9` |
| LIT-R02 `SHA256SUMS`, inside that archive | Manifest of 19 files | `f350b6bd642c2b6ef4bafd7e739e2e8e26b1faee5604b98cf2ffbfcfa43de9e0` |

Both inner manifests are committed **unchanged** under new names, so the hashes above verify them:

- [`LIT-R01/SHA256SUMS.original-package`](LIT-R01/SHA256SUMS.original-package);
- [`LIT-R02/SHA256SUMS.accepted-package`](LIT-R02/SHA256SUMS.accepted-package).

They were renamed so that nobody mistakes them for manifests of this folder, which differs from both packages.

**Freezes inside the packages** (committed, unchanged):

- LIT-R01 `05-Evaluation/FREEZE-1.sha256` (2026-12-23T14:36:55Z; file hash `ecc0f5b83e2d1a65a590a4ffd5c100d34764a52ac0b8e899d8fcf33006c97cf4`, recorded in `FREEZE-2.sha256`);
- LIT-R01 `FREEZE-2.sha256` (14:47:30Z);
- LIT-R02 `03-Cases/00-Frozen-Expectations.sha256` (15:34:43Z) and `01-Shared-Concepts-v1.sha256` (15:51:34Z).

## Why this folder has its own manifest

Neither package could keep its original manifest as a valid description of what is committed.

- **LIT-R01 is abbreviated.**
  - 963 generated files are omitted.
  - 4 authored files carry privacy edits.
  - See [`LIT-R01/ABOUT-THIS-COPY.md`](LIT-R01/ABOUT-THIS-COPY.md).
- **LIT-R02 is complete, but 5 files were edited after acceptance** to qualify the 61% claim and label one uncheckable reference. See [`LIT-R02/ABOUT-THIS-COPY.md`](LIT-R02/ABOUT-THIS-COPY.md).

[`DOCS-MANIFEST.sha256`](DOCS-MANIFEST.sha256) is therefore a **separate documentation manifest**:

- It lists every file under `docs/research/` except itself, by relative path, sorted.
- It was generated just before the commit that added this folder.
- It describes this folder only. It says nothing about the preserved packages; the hashes above cover those.

### What was committed and what was not

| Category | Committed | Not committed (location) |
|---|---|---|
| LIT-R01 authored reports, methodology, fixtures, expectations, scripts, scorecards | 35 files (4 privacy-edited) | — |
| LIT-R01 generated inputs | — | 68 files: regenerable, verified byte-identical ([LIT-R01 addendum](LIT-R01/ABOUT-THIS-COPY.md#reproducibility-addendum)) |
| LIT-R01 raw execution outputs | — | 895 files (preserved package only) |
| LIT-R02 package | 19 files (5 edited) | — |
| Original manifests | 2 (renamed, unchanged) | — |
| Consolidation documents | `README.md`, `DECISION-REGISTER.md`, `LIT-003-FINDINGS.md`, this file, `DOCS-MANIFEST.sha256`, two `ABOUT-THIS-COPY.md` | — |
| Compiled material (the harness classes, the LiteraryNLP builds the studies ran) | — | Never part of either package; compiled from `git archive` snapshots in temporary folders outside both packages |
| External source repositories inspected by the studies | — | R01 used read-only clones outside this repository; R02 read files through the GitHub API. Both pinned each repository by commit, recorded in `LIT-R01/04-Sources-and-Rights.csv` and `LIT-R02/06-Sources.csv`. |
| Study working files (search exports, DOI checks, the scripts that first generated R02's CSV files, progress checkpoints) | — | Not part of the accepted packages; the CSV files are the record |
| ZIP archives | — | The preserved packages above |

## How to verify

`docs/research/.gitattributes` turns off line-ending conversion for this folder. A checkout therefore reproduces the hashed bytes exactly, whatever the local `core.autocrlf` setting. The two LIT-R01 scorecards use CRLF line endings, as Python's `csv` module writes them.

From the repository root:

```sh
cd docs/research
shasum -a 256 -c DOCS-MANIFEST.sha256                      # every committed file
shasum -a 256 LIT-R01/SHA256SUMS.original-package LIT-R02/SHA256SUMS.accepted-package
                                                           # equal the inner-manifest hashes above
```

Comparing the copies with the original manifests:

- LIT-R01 gives **31 OK, 4 FAILED**; the 963 omitted files are skipped.
- LIT-R02 gives **14 OK, 5 FAILED**.
- The FAILED files are exactly those listed in the two `ABOUT-THIS-COPY.md` files.

```sh
(cd LIT-R01 && shasum -a 256 -c --ignore-missing SHA256SUMS.original-package)
(cd LIT-R02 && shasum -a 256 -c SHA256SUMS.accepted-package)
```

To verify a preserved package:

1. Check the archive's hash against the table above.
2. Extract it into a new, empty folder outside the repository.
3. Run `shasum -a 256 -c SHA256SUMS` in the package's top folder. Every entry should say OK.

## Independence

- One Claude Code session wrote both studies on 2026-12-23. It also wrote their fixtures, expectations, cases and scripts, ran the evaluations, and performed every check recorded in this folder.
- Hashes and freezes show that files did not change after the times stated. They do not show that the content is right.
- Nothing here has been independently verified.
