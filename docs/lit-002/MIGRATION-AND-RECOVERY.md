# Migration and recovery guide (0.1.0 → 0.2.0)

## Compatibility

0.2.0 adds packages and leaves every 0.1.0 type, signature and behaviour in place. The characterization
suite (`docs/lit-002/CHARACTERIZATION.md`) pins the released behaviour. `scripts/consumer-check.sh`
compiles and runs the unmodified 0.1.0 consumer sources against 0.2.0, as well as against the released
0.1.0 jar.

| Change | Kind | Action needed |
| --- | --- | --- |
| New exported packages `assessment`, `contract`, `journal`, `ontology`, `provider`, `revision`, `run`, `scope`, `span`; `uses provider.Provider` | additive | none |
| `interview.Interview.compare(State, State)` | additive public method | none |
| CLI command `demo` | additive | none |
| Module requires `java.base`, `java.management` | unchanged | none |
| Decision log: 0.1.0 JSONL (`DecisionLog`) still read and written; 0.2.0 adds the durable journal store | additive | optional migration below |
| `RulesAnalyzerProvider.VERSION` = `0.2.0` | new | provider plans that pin a version must name `0.2.0` |

No incompatibility was found. Applications that only use the 0.1.0 API need no changes. To adopt the
0.2.0 contracts, start from `docs/lit-002/GUIDE.md`.

## Migrating a 0.1.0 decision log

```java
Outcome<V1Migration.Receipt> r = V1Migration.migrate(Path.of("decisions.jsonl"), Path.of("store"),
        V1Migration.TornTail.REFUSE);
```

- Every line becomes one `decision.v1` entry. The body keeps the raw line, its decision ID and
  sequence, the type and the revocation reference.
- Retry keys derive from the source digest and the line number, so an interrupted migration can simply be
  run again. Committed lines are replayed, never duplicated.
- `MIGRATION-RECEIPT.json` is written last. Its presence means the migration completed. It records the
  source digest and the line → entry mapping.
- A torn final line is refused by default. With `TornTail.QUARANTINE` the line is copied to the private
  `quarantine/v1-torn-tail.bin` and is not migrated.
- The source file is never modified.

Reverse migration: `V1Migration.reverse(store, out)` writes a JSONL log (create-new, never overwrite). If
the store holds markers or non-v1 entries, or the result would not be a valid v1 log, the outcome is
`Partial` and gives the reason.

## Opening and recovering a store

`JournalStore.open(dir)` recovers automatically. `JournalStore.inspect(dir)` reports without repairing.
`store.recovery()` returns what happened (`RecoveryReport`): committed records, records rolled forward,
quarantined bytes, read-only state and its reason, and every action taken.

| Situation | What open does | What to do |
| --- | --- | --- |
| Complete, chain-valid records after `HEAD` (crash after write, before head update) | rolls them forward | nothing |
| Incomplete or damaged tail after `HEAD` | copies the tail to `quarantine/` (private) and truncates it | nothing; the quarantined bytes are kept for inspection |
| Damage at or before `HEAD`, missing or damaged `HEAD`, missing generation | opens **read-only**; never truncates a possibly committed record | copy the store; inspect `recovery().actions()`; restore the generation from a backup |
| Unknown frame version or flags, or unknown store major schema | read-only, `UNSUPPORTED` | use the LiteraryNLP version that wrote it |
| Leftover `HEAD.tmp` | removed | nothing |
| Interrupted purge (`purge/intent.json` present) | completes the purge if the new generation verifies, otherwise abandons it | nothing; check `recovery()` |
| Non-empty directory that is not a store | refused, `INVALID_INPUT` | point at an empty directory or a store |

Writes are refused while a store is read-only. An append that fails part-way returns `UNKNOWN` with
`needsRecovery`. Reopen the store, then retry the same request with the same retry key: if the first
attempt committed, the original receipt comes back (`replayed = true`). A different request under the same
key is refused (`CONFLICT`).

## Retention (AD-06)

| Operation | API | Result |
| --- | --- | --- |
| Archive | append `archive` with `Ledger.target(id, reason)` | the record stays and is marked archived |
| Revoke | append `decision.revoke` | the decision is withdrawn; history kept; undo restores it |
| Marked purge | `store.purge(ids, MARKED, policy, head)` | content-free marker; sequences kept |
| Marker-free erasure | `store.purge(ids, ERASE, policy, head)` | the history is rebuilt in a new generation without the records; sequences renumbered; superseded generations, quarantine copies and retry mappings for the removed records are cleaned |

Call `previewPurge(ids, mode, policy)` first. It lists targets, dependents and derived copies. Dependents
are refused (`REFUSE`), purged with the target (`CASCADE`), or kept with their reference rewritten
(`SUSPEND`). Notices that reference a target are always purged with it. The purge is refused
until cleanup completes. Deletion from external backups, other copies or the storage hardware is outside
the library and is never claimed.

## Rollback

0.2.0 never rewrites a 0.1.0 decision log. To return to 0.1.0, keep using the original JSONL log, or
produce one with `V1Migration.reverse`. Remove the 0.2.0 store directory when it is no longer needed.
