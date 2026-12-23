# LiteraryNLP 0.2.0 release guide

`org.dynamisengine:literarynlp:0.2.0` is the LIT-002 foundations release, qualified and corrected by
CLAUDE-LIT-002A. The core needs Java 25 and nothing else at run time: no network and no models. The
release is the annotated tag `v0.2.0` on `main`. The tagged commit and its tree are recorded in the
release receipt, which is kept outside the release tree because the tree cannot name its own commit.

## What changed since 0.1.0

The 0.2.0 foundations are listed in [CHANGELOG.md](../../CHANGELOG.md):
- contracts, exact spans, scoped projections and provider runs;
- the durable journal, the ontology and the revision ledger;
- sealed assessments and the author interview.

They are additive packages. The LIT-002A corrections ([CORRECTIONS.md](CORRECTIONS.md)) change some
behaviour that a 0.1.0 or 0.2.0 RC user can see:

| Area | Before | 0.2.0 | Action |
| --- | --- | --- | --- |
| Gender (F3, R01 D3) | Titles, names and occupation, kinship and animal nouns assigned gender; gender pruned candidates | Only the text's cited pronouns; no pruning; two different printed courtesy titles on one name stay apart | A consumer that answers questions **by position** may now name a different candidate. Answer by entity or by the explanation text. Recorded 0.1.0 decisions keep their meaning, because they store the entity. |
| `questions --json` (F2) | Member order varied per launch | Fixed member order | None (values unchanged); byte comparison now works |
| Source manifests (F1) | Extensions dropped; digest `manifest.v1` | Extensions kept, private and versioned; digest `manifest.v2` when extensions exist, unchanged `manifest.v1` otherwise | Recordings sealed against an RC digest of a manifest **with** extensions need `ManifestMigration.verify` and `Assessments.seal(…, receipt)` |
| Alignment (K5, R01 D2) | A paragraph moved within its item gave EDITED or SPLIT | MOVED when the move is unambiguous | Refolding such a journal gives MOVED and APPLIED. Recorded notices are kept and not reissued. |
| Editorial checks (P2) | Linear scans per finding | Per-call lookup index | None: findings are byte-identical (`IndexedChecksEquivalenceTest`, `scripts/equivalence/check.sh`) |
| Orr/Kel recording (F4) | First option implied a second witness | "Yes, Kel means the cutting of the rope" | None for the API; the demo now has 30 checks |

The 0.1.0 API (types, signatures, CLI commands and file formats) is still present.
`scripts/consumer-check.sh` runs both the released 0.1.0 consumer and the unmodified 0.1.0 consumer
sources against 0.2.0. Exactly one test fails: the positional answer above.

## Using it

```xml
<dependency>
    <groupId>org.dynamisengine</groupId>
    <artifactId>literarynlp</artifactId>
    <version>0.2.0</version>
</dependency>
```

Optional modules: `literarynlp-onnx` (ONNX Runtime 1.32.0) and `literarynlp-burrtoken` (BurrToken 1.1.0).
See [docs/LICENSES.md](../LICENSES.md). `literarynlp-eval` is comparison-only and is never installed or
distributed.

Building from the tag:

```bash
git clone https://github.com/ljramones/LiteraryNLP && cd LiteraryNLP && git checkout v0.2.0
mvn -o clean install                                   # parent + core (needs only a populated ~/.m2)
java -jar literarynlp-core/target/literarynlp-0.2.0.jar demo
mvn -o clean verify -Pburrtoken,onnx,eval              # all modules; asset-gated tests skip and say so
```

The asset-gated tests run only when their assets are given. A skip is reported as a skip, never as a
pass:

| Test set | Asset | How to provide it |
| --- | --- | --- |
| ONNX regression (`literarynlp-onnx`, 106 tests with the model, 16 without, 8 of them skipped) | MiniLM-L6-v2 ONNX export | `-Dliterarynlp.onnx.model=<dir>` or `LITERARYNLP_ONNX_MODEL_DIR` |
| BurrToken tokenizer parity | vocabularies, a GGUF file and the tokenizer oracle | `LITERARYNLP_BURRTOKEN_VOCAB_DIR`, `LITERARYNLP_BURRTOKEN_LLAMA32_GGUF`, `LITERARYNLP_BURRTOKEN_ORACLE` |
| OpenNLP comparison | OpenNLP English models | `scripts/setup-opennlp-models.sh` (opt-in download) or `-Dliterarynlp.opennlpModels=<dir>` |
| CoreNLP reference record | a local CoreNLP clone, read only | `-Dliterarynlp.corenlp=<clone>` or `LITERARYNLP_CORENLP` |

## Migration notes

- **0.1.0 decision logs:** the guide in
  [docs/lit-002/MIGRATION-AND-RECOVERY.md](../lit-002/MIGRATION-AND-RECOVERY.md) still applies
  (`V1Migration.migrate` and `V1Migration.reverse`; the source log is never modified).
- **RC manifests with extensions:**

  ```java
  Outcome<ManifestMigration.Receipt> r = ManifestMigration.verify(manifest, recordedRcDigest);
  Assessments.seal(projection, reading, manifest, r.value());   // refused without a verified receipt
  ```

  The receipt (`manifest-migration.v1`) states which extension values the old digest never covered.
  Those values cannot be recovered from the old digest, and nothing is rewritten. CLI equivalent:
  `literarynlp manifest <dir> --migrate <recorded digest>`.
- **Journals refolded under 0.2.0:** decisions whose premise paragraph moved within its item change
  from STALE to APPLIED. Their earlier notice entries are kept in the append-only journal.

## Selecting 0.1.0 again (rollback)

Nothing in 0.2.0 moves or republishes 0.1.0. The `v0.1.0` tag and its artifacts stay as published.

- **Maven:** depend on `<version>0.1.0</version>`. The 0.1.0 artifacts in `~/.m2` are kept alongside
  0.2.0.
- **Source:** `git checkout v0.1.0` (or `git worktree add ../LiteraryNLP-0.1.0 v0.1.0`).
- **Data:** 0.2.0 never rewrites a 0.1.0 decision log. Keep using the original JSONL, or produce one with
  `V1Migration.reverse(store, out)`, which creates a new file and never overwrites. 0.1.0 cannot read a
  0.2.0 journal store directory. Remove the directory when it is no longer needed.
- **Withdrawing 0.2.0** is never done by moving, deleting or re-tagging `v0.2.0`. A fix is a new
  version.

## Benchmarks

Edited recomputation, warm, p95: **406 ms** at 100k words (was 591 ms) and **5.5 s** at 1M words (was
66 s), with results identical to the unoptimized build. For a 1M-word book use `-Xmx8g` (peak RSS 8.5 GiB).
See [PERFORMANCE.md](PERFORMANCE.md) for the commands, the raw-data summary and the before/after table.
The campaign script is `scripts/lit002a/perf-campaign.sh <label> <classes-dir> <out-dir> [phases]`. Its
raw output, which contains machine details, stays in ignored storage.

## Limitations

- **No live literary reader.** The reading bundled for the demo is a recording, and its author inputs
  are scripted. A sealed whole-work reading (U13) is not claimed, and neither is reading quality.
- **The rules analyzer** does not derive knowledge, testimony, reception or obligation from prose. It
  merges same-name strangers and reads reported speech as narration. See
  [R01-FINDINGS.md](R01-FINDINGS.md) for these and the other LIT-003 items.
- **Topic closure** holds for a structurally identical topic. A reworded aspect opens a new topic
  (INT-06, carried into LIT-003).
- **Performance:** the 100k and 1M targets are met at p95, as are the 1M latency stretch and the 1M memory
  target at `-Xmx8g`. The 100k stretch (350 ms) and the 8 GiB stretch are not met. With hundreds of distinct
  names, name linking and the interview's form lookups grow with cast size times book length: about 31 s per
  recomputation at 1M words with 1,000 names. See [PERFORMANCE.md](PERFORMANCE.md).
