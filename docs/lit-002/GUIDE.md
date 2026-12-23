# LiteraryNLP 0.2.0 guide

0.2.0 lays the foundations for an independent literary reader. It adds no live reader: the literary
reader itself is LIT-003 (AD-05). It adds:

- exact source scopes;
- deterministic, leak-free first readings;
- a durable decision journal with recovery and retention;
- a typed ontology with epistemic rules;
- revision-aware decisions;
- the sealed-assessment workflow that gates the author interview.

Everything runs locally with the JDK only. There are no network calls, model downloads or provider
calls.

## Run the demonstration

```
java -jar literarynlp-0.2.0.jar demo
```

This runs the commission's nine-step acceptance scenario on the invented Orr/Kel story in a temporary
directory, which it deletes afterwards. Use `--dir <empty dir>` to keep the files. It prints every
observation and exits 0 only when all of them hold. The literary reading in it is a **recording**: it proves
the workflow, not reading quality.

## 1 · Describe the source

A source is a manifest plus content files (`literarynlp.manifest.v1`, see `SCHEMAS.md`). Each item has:

- a stable key and a role (`prose`, `note`, `research`, `outline`, `synopsis`);
- ordinals per sequence (`reading`, `publication`, …);
- a composition state: `WRITTEN`, `PARTIAL`, `UNWRITTEN` or `PLANNED`;
- an authorization: `INCLUDED` or `WITHHELD`;
- a processing state: `PENDING`, `READ` or `FAILED`;
- `gapVisible`, which makes an unwritten or planned item show as a content-free gap.

Titles and synopses are author-private and never projected.

```java
SourceSnapshot source = SourceSnapshot.load(Path.of("my-book"));          // manifest.json + files
Projection all = Projection.project(source, Scope.retrospective(source.manifest())).value();
Projection firstThree = Projection.project(source, Scope.firstReading(source.manifest(), "part-1/ch3")).value();
```

A projection holds only what its scope may see: visible items under local IDs, gaps without titles, and
coverage. Notes, withheld items and anything after the boundary are absent. A failed mandatory item makes
coverage incomplete. The projection's digest depends on visible inputs only, so a changed ending never
changes a first reading of an earlier prefix (verified by the H2 leak matrix).

## 2 · Read with Core

```java
FirstReadingRun.Result r = FirstReadingRun.run(Workspace.of(source), Scope.firstReading(source.manifest(), "part-1/ch3"),
        ProviderPlan.core(), List.of(new RulesAnalyzerProvider()), workers, new ScopedCache()).value();
```

This gives a journal per boundary, an evidence report, evidence questions, a run manifest (inputs,
plan, environment, coverage) and a receipt with timings. Only providers the plan names are used.
Inference is off unless the plan allows it, and imports from external tools are admitted only for the
exact projection they were generated from (`ImportAdmission`).

## 3 · Keep decisions in a journal

```java
JournalStore store = JournalStore.open(Path.of("decisions"));             // recovers on open
Outcome<Commit> c = store.append(new AppendRequest("my-retry-key-1", store.head(), "decision", body),
        Cancellation.NONE);
```

- Every append names the head it expects.
- If the head has moved, the append is refused (`CONFLICT`).
- Retrying with the same key and the same request returns the original receipt; different content is
  refused.
- See `MIGRATION-AND-RECOVERY.md` for recovery, 0.1.0 log migration, archive, revoke and both purge modes.

## 4 · Decisions across revisions

`revision.Ledger` reads decisions (`Ledger.decision(topic, action, answer, …, premises, supersedes, extra)`)
and folds them against the current text, keeping four axes independent:

| Axis | Changed by | Values |
| --- | --- | --- |
| Evidence | text alignment of each premise | CURRENT, SHIFTED, MOVED, EDITED, AMBIGUOUS, DELETED |
| Authority | the author only: supersede, revoke, undo | ACTIVE, SUPERSEDED, REVOKED, UNDONE |
| Applicability | evidence plus premise semantics | APPLIED, STALE (edited, negated, deleted, or a position-sensitive premise moved), SUSPENDED (ambiguous anchor, unresolved subject) |
| Discussion | topic close and author-only reopen | OPEN, CLOSED, REOPENED |

```java
RevisionHistory history = new RevisionHistory().commit(itemsV1).commit(itemsV2);
Ledger.View view = Ledger.fold(store.entries(), itemsV2, history, subject -> true);
```

How alignment behaves:

- `revision.Alignment` never moves a decision by wording alone.
- A line that is repeated, or that survives only as text, is AMBIGUOUS and suspends application.
- Identical lines by different speakers are told apart by their context.
- Committed revisions form a lineage: a line that is moved and later negated is reported as negated.
- The ledger emits a notice only for a material change of applicability. Recording a notice with a retry
  key derived from its notice key makes it appear once, even after retries.

## 5 · Assessments and the interview

The interview is gated by a complete literary assessment that the author has actually received:

```java
SealedAssessment a = Assessments.seal(projection, reading, source.manifest()).value();  // binds everything
Assessments.store(store, a);                                                            // not an acknowledgment
Assessments.present(store, a, "my-app");                                                // after delivery
AuthorInterview interview = AuthorInterview.open(store, projection, aliasResolver).value();
```

`open` refuses with a coded reason:

- `NO_READER`;
- `SEAL_INVALID`;
- `PREFIX_REPORT`;
- `PARTIAL_COVERAGE`;
- `WRONG_REVISION`;
- `NOT_PRESENTED` (sealed, but no delivery receipt; this survives restarts).

The interview asks one question at a time:

- `current()` returns the single current question, with its alternatives, reasons and time of discovery.
- The author can `answer(id, exactWords, alternativeOrNull, echoOrNull)`, `skip`, `defer`,
  `ambiguous`, `close`, `closeTopic`, `stop`, `reopen` (author only), `classify` an earlier answer, or
  record an `idea`.
- Answers keep the exact words. An echo (the system's reading of the answer) stays unconfirmed. An
  ignored echo never becomes canon.
- Paraphrases (the same topic after alias resolution) and dependents of settled topics are suppressed.
  Uncertain overlaps are quarantined. Unrelated questions continue.
- `recall(topic)` returns the answers, adopted and rejected alternatives, and the close reason.

Direct corrections bypass only the gate. For example, `IdentityCorrection` (two characters are, or are
not, the same person):

- `preview` computes the effect on a disposable branch with the released replay;
- `confirm` commits against the previewed head (a moved head means preview again);
- `undo` appends a compensating entry;
- `compare` shows the difference between two states.

## 6 · Ontology

`ontology` holds typed records with metadata (`literarynlp.ontology.v1`): occurrences, agents,
forms, roles, tenures, events, states, propositions, utterances, uptakes, grounds, issues, relations,
pronouns, transitions, places and things.

`Reasoner` implements R1–R12:

- access, attention, reception, comprehension, recall and availability stages;
- knowledge only from received, warranted grounds;
- origins;
- bridges;
- inference;
- perspective checks (H10);
- comparison;
- lies only with evidence of intent.

`IdentityGraph` keeps reviewed identity per domain and refuses contradictions with the path that causes
them. `TemporalNetwork` checks interval constraints. Gender is never inferred.

## Limits

- No live literary reader (LIT-003). The bundled reading is a recording and proves the workflow only.
- No fine-grained dependency index: every recomputation is a full scoped recomputation
  (`PERFORMANCE.md`).
- Honorific gender cues (CLM-05) remain a recorded gap of the rules analyzer.
- Network isolation is demonstrated with macOS `sandbox-exec` (see `scripts/consumer-check.sh`). Not
  observing a leak does not prove physical isolation.
