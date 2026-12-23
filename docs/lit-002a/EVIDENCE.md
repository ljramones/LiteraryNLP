# LIT-002A evidence index

**Base.** LIT-002 handoff `92f845fdc0345d140db883fbbc33ceff91359213` (branch `lit-002-foundations`).

**Work.** Branch `lit-002a-release`, in an isolated worktree.

**Release.** `org.dynamisengine:literarynlp:0.2.0`, tag `v0.2.0`. The release commit, tag object and post-publication checks are recorded in the release receipt, which is kept outside the release tree as the commission requires.

## Commits since the handoff

Correctness and performance changes are in separate commits. Each correctness fix has a regression test that fails on a copy of the handoff and passes on the fix.

| Commit | Kind | Change |
| --- | --- | --- |
| `3787c19`, `eb5186f` | fix | F2: identical machine-readable output between launches and locales |
| `4d4604c` | fix | F4: the Orr/Kel prompt, with a narrated-sighting positive control |
| `62634d4`, `44ff401` | fix, test | F3: no gender from titles, names or nouns; faithful mode and CLI controls |
| `4e9ac4f` | fix | F1: lossless, private, versioned manifest extensions (API-01) |
| `1f49748` | test | consumer check: the F3 difference and the replay of a 0.1.0 decision |
| `24e3a74` | test | F5: extension and alias leak cells; a setting positive control |
| `d3f2a21` | bench | varied-cast control, 1M warm option, campaign script |
| `fcfcc45` | fix | K5 (LIT-R01 D2): a paragraph moved within its item aligns as MOVED |
| `4b27539` | test | CLM-05 (LIT-R01 D3): R01 gender cases; the known LIT-003 limitations pinned |
| `0cd8e70` | test | F5: opaque visible IDs |
| `9c830dd` | fix | the eval CoreNLP location is explicit (portable path) |
| `98dc6af` | perf | P2: an immutable per-call index for the editorial checks |
| `38419f8` and later | docs | corrections, findings, performance, traceability, release notes |

## Where each requirement is evidenced

| Area | Evidence |
| --- | --- |
| Reference freeze (§2) | The handoff was exported and built outside the branch: core 224, burrtoken 69, eval 15 (1 skipped), onnx 106. All 27 original demo checks are kept. Three named checks are added, including the exact labels that the reading is RECORDED and the author inputs are SCRIPTED: demo `PASSED 30/30 observations` ([DEMO-TRANSCRIPT.md](DEMO-TRANSCRIPT.md)). |
| Corrections F1–F5, K5, CLM-05 (§3) | [CORRECTIONS.md](CORRECTIONS.md). Regressions against the handoff copy: F1, F2, F3 and F4 fail there and pass here. The R01 tests fail on the handoff (9 of 17: 4 gender, 5 within-item move) and pass here. |
| Inherited invariants (F5) | [COVERAGE.md](COVERAGE.md) maps each invariant to its tests. The inherited fault and recovery suites run on invented disposable stores, including the seeded 1,000-write crash campaign with real process kills. `SettingSensitivityTest` shows that a changed setting changes a permitted result. |
| LIT-R01 findings | [R01-FINDINGS.md](R01-FINDINGS.md). Fixtures are byte copies in `fixtures/lit002a/r01`, their SHA-256 sums equal the research package's, and the package itself is unmodified. |
| Performance (§4) | [PERFORMANCE.md](PERFORMANCE.md). 100k p95 591 → 406 ms. 1M p95 66.4 → 5.51 s. 1M RSS 8.52 GiB at `-Xmx8g`. |
| Equivalence (P3) | `STRICT=1 scripts/equivalence/check.sh`: 60 CLI outputs, byte-identical between the correctness-fixed and P2 builds. `IndexedChecksEquivalenceTest`: indexed and unindexed checks give byte-identical findings over fixture, seeded, promise and adversarial inputs, with a coverage control. Three deliberate index mutations are all caught. All 12 scaling series and every warm run give identical result digests. |
| Traceability (§5.6) | [TRACEABILITY.md](TRACEABILITY.md) and [TRACEABILITY.csv](TRACEABILITY.csv): 159 rows, 77 Passed, 7 Partial (all carried), 75 Deferred, 0 Failed. |
| Release documents (§5.5) | [CHANGELOG](../../CHANGELOG.md), [RELEASE-GUIDE.md](RELEASE-GUIDE.md) (changes, usage, migration, rollback, limitations), API notes ([docs/lit-002/API-MAPPING.md](../lit-002/API-MAPPING.md) and the release guide), benchmark commands and the raw-data summary ([PERFORMANCE.md](PERFORMANCE.md)), the demo transcript. Historical LIT-002 documents are unchanged. |

## Test counts at the release candidate

**Qualification build:** `-Pburrtoken,onnx,eval`, ONNX model and CoreNLP clone configured, offline, Java 25.0.4.

| Module | Tests | Failures | Errors | Skipped |
| --- | --- | --- | --- | --- |
| literarynlp (core) | 287 | 0 | 0 | 0 |
| literarynlp-burrtoken | 69 | 0 | 0 | 0 |
| literarynlp-eval | 15 | 0 | 0 | 0 |
| literarynlp-onnx | 106 | 0 | 0 | 0 |
| examples/consumer-v2 | 8 | 0 | 0 | 0 |
| examples/consumer (0.1.0) | 4 | 0 | 0 | 0 |

**Bare clone:** a `git clone` with no asset configured and every asset environment variable unset.

| Build | Result |
| --- | --- |
| Default reactor | core 287, 0 skipped. The core needs nothing but the JDK. |
| `-Pburrtoken,onnx,eval` | burrtoken 69 (58 skipped: vocabularies and GGUF not configured); eval 15 (3 skipped: CoreNLP and the OpenNLP models not configured); onnx 106 (0 skipped, see below) |
| onnx with the model absent (`-Dliterarynlp.onnx.model=<empty dir>`) | 16 reported: 8 pass (7 model-absent behaviour tests, 1 WordPiece control), 8 skipped |

**106 versus 16.**
- With the model present, the parity and embedding tests expand from the model's own tokenizer and vocabulary into 106 cases.
- Without it, the class-level assumptions skip whole classes. Surefire then reports 16 cases, 8 of them skipped.
- A skip is reported as a skip and never counted as a pass. Rows that depend on skipped tests are Unmeasured in the traceability.
- As a test-only convenience, the ONNX tests look in the conventional Chroma cache when no model is configured. That is why a bare clone on a machine that has the cache runs all 106. The library itself uses only the explicit property or environment variable.

**CoreNLP portable path.** The comparison is configured with `-Dliterarynlp.corenlp=<clone>` or `LITERARYNLP_CORENLP`:
- unconfigured: 1 skipped;
- configured: 2 run, 0 skipped;
- configured with a directory that is not a clone: fails.

## Consumers, compatibility and network denial (§5.3–5.4)

`scripts/consumer-check.sh` at the release candidate:

1. `examples/consumer` (pinned to 0.1.0) passes against the released 0.1.0 jar.
2. The unmodified 0.1.0 consumer sources compile against 0.2.0. 3 of 4 tests pass. The 1 failure is the documented F3 difference (an answer chosen by position names another explanation), and the script requires exactly that result. A recorded 0.1.0 decision replays with its meaning.
3. `examples/consumer-v2`, a named module, passes 8 tests against 0.2.0. It also runs on the module path.
4. The packaged CLI demo passes 30/30.
5. **Network denial:** a positive control first shows that sockets are refused inside the macOS sandbox profile. The demo then passes 30/30 with all networking denied, and so do the consumer-v2 tests (8 cases).

**Dependencies and exports.**
- The core has no runtime dependencies beyond the JDK ([LICENSES.md](../LICENSES.md)).
- Optional modules are built only with their profiles.
- The JPMS module `org.dynamisengine.literarynlp` exports the packages listed in [docs/lit-002/API-MAPPING.md](../lit-002/API-MAPPING.md).
- Migration of 0.1.0 decision logs is reversible, and archive, revoke, marked purge and marker-free erase are covered by the journal suites ([COVERAGE.md](COVERAGE.md)).

**Policy-aware evaluation.** `reports/qualification/policy-aware-0.2.0.json` is unchanged at the release candidate. Re-running `eval` shows that the frozen `pairs` and `pairsPolicyAware` results are identical to the F3 record.

## Not claimed

- A live literary reader or reading quality.
- Full U13.

See [TRACEABILITY.md](TRACEABILITY.md#claims-not-made).
