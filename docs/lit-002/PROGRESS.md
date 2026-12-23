# LIT-002 progress log (0.2.0 release candidate)

Living document for the CLAUDE-LIT-002 commission. It records completed work, outstanding tasks,
failing tests and exact steps for resuming after an interruption. Newest entries at the bottom of
each section. No push, no tag: everything stays local until the owner reviews it.

## Baseline (verified)

- Local annotated tag `v0.1.0` resolves to `b50bdfe99de344a17f32518682a509f6cd6f7e4a` (= `main`, = `origin/main`).
- Work happens in a separate worktree `../LiteraryNLP-lit-002` on branch `lit-002-foundations`, created
  from `v0.1.0`. The main checkout stays on `main`, clean. `release/0.1.0-rc` also points at `b50bdfe`.
- First-run baseline in the clean worktree (offline, disposable Maven repository `.work/m2`):

| Suite | Result | Note |
| --- | --- | --- |
| core | 70 run, 0 failed | |
| BurrToken (`-Pburrtoken`, local assets) | 69 run, 0 failed | |
| ONNX (`-Ponnx`) | 16 run, 8 skipped, 0 failed | model directory pointed at an empty folder: the commission forbids model inference, so the 90 model-backed checks reported for 0.1.0 are not re-run |
| eval (`-Peval`) | 15 run, 0 failed | |
| consumer (`scripts/consumer-check.sh`) | 4 run, 0 failed | library jar sha256 `c55ab29a…85b`, identical to the released jar |

- First-run finding: `ModelAbsentTest.theModelPathComesFromTheCaller` fails when the environment
  variable `LITERARYNLP_ONNX_MODEL_DIR` is set (the test assumes it is unset). Released behaviour,
  recorded in `CHARACTERIZATION.md`; not a 0.2.0 regression.

## Resume instructions

1. `cd` to the worktree `LiteraryNLP-lit-002` (sibling of the main `LiteraryNLP` checkout).
   `git status` must be clean or contain only the work in progress described below.
2. Build helper (ignored, not committed): `.work/lit002/mvnw.sh` wraps
   `mvn -o -B -Dmaven.repo.local=$PWD/.work/m2 -Dmaven.repo.local.tail=~/.m2/repository,<main checkout>/.work/m2`
   plus the BurrToken asset properties from `docs/BURRTOKEN.md` and an empty ONNX model directory.
   If it is missing, recreate it from that description.
3. Core only: `.work/lit002/mvnw.sh -pl literarynlp-core test`.
   Everything: `.work/lit002/mvnw.sh clean install -Pburrtoken,onnx,eval`.
4. The commission documents are copied to `.work/lit002/package/` (ignored).
5. Continue with the first unchecked item under "Outstanding".

## Milestones

- M1 step 1: `ReleasedBehaviourTest` (10 tests) and `CHARACTERIZATION.md` (inventory, error catalogue by cause).
- M2 contracts (`9a0db75`): `contract` (CanonicalJson, TypedDigest, DigestDomain, Status, Outcome, Critical) and `span`
  (TextItem, ByteSpan, ItemSpan, Graphemes, Units, SearchForm, QuoteBinder). Golden vectors from
  `scripts/contracts/canonical_json_vectors.py`. Tests: CanonicalJsonTest 10, UnicodeFixtureTest 10.
- M3 scope (`851e43d`): `scope` (manifest, snapshot, scope, projection, local IDs). ProjectionTest 10.
- M4 providers (`12b675e`): `provider` (plan, descriptor, catalog, rules analyzer, import admission, exact budget,
  windows, online checkpoints) and `run` (FirstReadingRun, RunManifest, RunReceipt, Environment, Workspace,
  ScopedCache). ProviderAdmissionTest 10, LeakMatrixTest 2 (100 cells x 2 worker counts, 4 fresh JVMs).
  Core suite: 122 tests, 0 failures.
- M5 journal (`20b51fc`): `journal` (JournalStore, Frame, Head, AppendRequest, Receipt, RecoveryReport,
  V1Migration). JournalStoreTest 16, RetentionTest 7, V1MigrationTest 6, CrashCampaignTest 4 (seed 0x11E002,
  1,000 torn writes: 69 rolled forward, 871 quarantined, 60 nothing written, 0 failures; real halts at
  each boundary; forced kills; 3 writer processes). Core suite: 155 tests, 0 failures.
- M6 ontology: `ontology` (Rid, Meta, OntRecord with 19 record types, OntologyStore views/trace/tally, Reasoner
  R1-R12 and H10, IdentityGraph, TemporalNetwork, EventIndex). OntologyExamplesTest 23 (Letter + control, Map,
  Rope, two events, relays, memory, lie, conflict, gaps, identity closure, title succession, transitions, time,
  pronouns per speaker, provenance, validation, separate scoring). Commit `49b4db8`; core 178.
- M7 revision: `revision` (Alignment K5, RevisionHistory, Premise, Topic, Ledger K10). AlignmentTest 11,
  LedgerTest 7 (four axes, revoke/undo/supersede, author-only reopen, notices deduplicated, archive,
  two identical quotes through move/negate/split/repeat/delete, Revised clue). Core 196.

## Outstanding

- [x] 1 Freeze and characterize: characterization tests on released behaviour, error catalogue
- [x] 2 K1 canonical JSON, K2 digests, K3 spans/graphemes, K8 results, K11 run manifest
- [x] 2 SRC-01 manifest, K6 scope and projection, coverage, gaps
- [x] 2 SRC-03/04 transformation and quote binding, Unicode fixture
- [x] 2 Ontology records, rules and typed examples (Letter, Map, Rope, Revised clue, two events, omitted clause, shared body, identity bridge)
- [x] 3 K7 provider plan/admission, import admission, token budget SPI, H2 leak matrix
- [x] 4 K9 journal v2 store, retry, recovery, v1 migration, AD-06 retention, crash campaign
- [x] 4 K5 alignment, K10 four axes, notices
- [ ] 5 K12 assessment seal and presentation, interview session, identity correction, revision scenario
- [ ] 6 Performance, compatibility, consumers, network denial
- [ ] Demonstration command, docs, traceability, privacy audit, final clean build, handoff

## Failing or skipped tests

(none outstanding)
