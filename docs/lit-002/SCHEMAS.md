# Schema catalogue (0.2.0)

Every persisted or exchanged 0.2.0 document has a versioned `schema` identifier, uses K1 canonical JSON and
is identified, where it needs an identity, by a K2 typed digest. Readers refuse unknown major schemas
(`UNSUPPORTED`). They also refuse records that list, under `"critical"`, extension members they do not
understand (`contract.Critical`). Unknown non-critical members are ignored. They are preserved in journal
records, whose bodies are stored verbatim. The source manifest's canonical form and digest omit them,
which is a known gap (API-01, partial). 0.1.0 schemas are unchanged and still read.

## K1 · Canonical JSON `literarynlp.canonical-json.v1`

| Rule | Value |
| --- | --- |
| Encoding | UTF-8 without BOM; strings are not normalised (`e\u0301` and `é` stay different) |
| Members | Sorted by UTF-16 code units; duplicates refused |
| Numbers | Integers only, within ±(2^53 − 1); fractions refused |
| Escapes | Only `"`, `\` and C0 controls (`\b \f \n \r \t`, else `\u00XX`); everything else raw |
| Parse limits (`Limits.DEFAULT`, untrusted input) | 16 MiB document, depth 64, 4 Mi chars per string, 1024 per key, 65,536 members, 1 Mi elements |
| Write limits for library output (`Limits.OUTPUT`) | 1 GiB, depth 64, 64 Mi chars, 1024 per key, 1 Mi members, 16 Mi elements (added in 0.2.0 after the benchmark showed a 100k-word first reading needs about 31 MB) |
| Independent oracle | `scripts/contracts/canonical_json_vectors.py` → `fixtures/contracts/canonical-json.v1.json` |
| JSON Lines (large results) | `writeLines` / `parseLines`: one canonical value per line, each ended by `\n`; limits per line; empty lines, non-canonical lines and a missing final line feed are refused with the byte offset. `FirstReadingRun.writeJournalLines` streams the journal channel as a header line `{count, schema}` followed by one journal per boundary |

## K2 · Typed digests

Wire form `sha256:<domain>:<64 lowercase hex>`. The hash is SHA-256 over
`"literarynlp-digest" 0x00 <domain ASCII> 0x00 <u64 big-endian length> <bytes>`, so equal bytes in
different domains never collide. Domains (`contract.DigestDomain`):

`item-content.v1`, `manifest.v1`, `projection.v1`, `local-id.v1`, `run-manifest.v1`, `provider-plan.v1`,
`import-input.v1`, `assessment-content.v1`, `assessment-seal.v1`, `presentation.v1`, `journal-record.v1`,
`journal-request.v1`, `retry-key.v1`, `topic.v1`, `notice.v1`, `generation.v1`, `export.v1`,
`migration-source.v1`, `reader-entry.v1`, `preview.v1`, `run-result.v1`.

## Documents

| Schema | Owner | Purpose | Notes |
| --- | --- | --- | --- |
| `literarynlp.manifest.v1` | `scope.SourceManifest`, `ManifestItem` | Ordered binder-like snapshot: stable item keys, role, ordinals per sequence, composition, authorization, processing, gap visibility, content digest; private title and synopsis | `SourceSnapshot.load` reads `manifest.json` plus each item's `file`, confined to the directory, no symbolic links |
| `literarynlp.projection.v1` | `scope.Projection` | What a scope may see: visible items with local IDs, content-free gaps, coverage | Digest depends on visible inputs only (H2) |
| `literarynlp.run-manifest.v1` | `run.RunManifest` | Operation, projection, item revisions, plan and its digest, configuration, environment, coverage, completion, outputs | Timings live in the separate `RunReceipt` |
| `literarynlp.first-reading.v1` | `run.FirstReadingRun` | Journal channel of a first reading | Ten reader-visible channels: journal, report, questions, ids, diagnostics, pagination, cache, logs, export, manifest |
| `literarynlp.export.v1` | `run.FirstReadingRun` | Export of report and journals | |
| `literarynlp.journal-store.v2` | `journal.JournalStore` | Store descriptor (`STORE`) | Layout below |
| `literarynlp.migration-receipt.v1` | `journal.V1Migration` | Source digest of the v1 log, line → entry mapping, torn-tail handling; rewritten on purge | Written last; its presence means the migration completed |
| `literarynlp.decision.v2` | `revision.Ledger` | Body of a `decision` journal entry: topic, action, the author's exact answer, concerns (UNCLASSIFIED by default), anchored premises, supersedes | Interview answers add question, assessment, alternatives offered, chosen alternative, unconfirmed echo, reason, discovery time |
| `literarynlp.assessment.v1` | `assessment.SealedAssessment` | K12 sealed assessment: kind, source revision, visible scope, reader, settings, coverage, entries, replay flag, content digest, seal | ID = `as` + 20 hex of the seal |
| `literarynlp.recorded-reading.v1` | `assessment.RecordedReading` | A recorded reader's entries with reader identity, version, kind (RECORDED or LIVE), settings, completeness and the source manifest digest it read | 0.2.0 ships only the invented recording in `fixtures/lit002`; replay proves workflow only |
| `literarynlp.ontology.v1` | `ontology.Meta` | Metadata on every typed record: producer, version, origin, world, branch, disclosure, visibility | Records in `ontology.OntRecord` |
| `literarynlp.lit002-benchmark.v1` | `bench.Lit002Benchmark` | Performance observations | See `PERFORMANCE.md` |

## Journal store `literarynlp.journal-store.v2`

```
<store>/STORE                      schema, random store ID
<store>/CURRENT                    active generation
<store>/lock                       advisory file lock (one writer per store; JVM-wide lock map as well)
<store>/gNNNNNN/journal.lnj        framed records
<store>/gNNNNNN/HEAD               committed head {generation, sequence, record}
<store>/gNNNNNN/MIGRATION-RECEIPT.json   only for migrated stores
<store>/quarantine/                private (0700/0600) copies of damaged or torn tails
<store>/purge/intent.json          present only while a purge is in progress
```

Record frame (K9): magic `LNJ2`, u16 version 1, u16 flags, u16 header length 120, u16 kind (1 entry,
2 marker), u64 sequence, 32-byte previous record hash, 32-byte retry digest, 32-byte request digest,
u32 payload length, canonical JSON payload `{kind, body}`, then the `journal-record.v1` digest of
header and payload. Lengths are checked before allocation. Unknown versions or flags make the store
read-only.

### Entry kinds

| Kind | Written by | Body |
| --- | --- | --- |
| `decision` | interview answers, direct corrections, ledger users | `literarynlp.decision.v2` |
| `decision.revoke`, `decision.undo`, `archive`, `proposal.declined` | author | `{actor, target, reason, refs}` (+ `candidate` for a declined proposal) |
| `topic.close`, `topic.reopen` | author (reopen is refused for any other actor) | `{actor, topic, reason}` |
| `notice.changed` | system (deduplicated by key) | `{decision, topic, from, to, key, reasons, refs}` |
| `assessment.sealed` | consumer | `{assessment}` (the full `literarynlp.assessment.v1`) |
| `assessment.presented` | consumer, after delivery | `{assessment, seal, consumer, refs}` |
| `question.skipped`, `question.deferred` | author | `{actor, assessment, question, reason}` |
| `interview.stopped` | author | `{actor, assessment, at}` |
| `answer.classified` | author | `{actor, target, alternative, refs}` |
| `author.idea` | author | `{actor, words, assessment, status: UNCLASSIFIED}` |
| `decision.v1` | `V1Migration` | `{line, text, v1Id, seq, type, revokes, refs}`; `text` is the raw 0.1.0 line |
| `purged` (marker) | marked purge | empty body; sequence kept |

`refs` lists the entries a record depends on; purge previews and cascades follow it.

## 0.1.0 schemas (unchanged)

`literarynlp.book.v1`, `literarynlp.analysis.v1`, `literarynlp.journal.v1`, `literarynlp.retrospective.v1`,
`literarynlp.decision.v1` (JSONL decision log), `literarynlp.setting.v1`, `literarynlp.evaluation.v1`,
`literarynlp.benchmark.v1`, `literarynlp.plaintext.v1`, `literarynlp.evidence-report.v1`.
