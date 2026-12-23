# API mapping: contracts → 0.2.0 types

Every 0.2.0 contract maps to public types in module `org.dynamisengine.literarynlp`. The 0.1.0 packages
(`analysis`, `bench`, `booknlp`, `cast`, `cli`, `editorial`, `eval`, `events`, `interview`, `json`, `reading`,
`source`, `text`) are unchanged,
apart from the additive `Interview.compare`. `docs/API.md` stays the 0.1.0 consumer contract.

| Contract | Package · type | Entry points | Schema | Tests |
| --- | --- | --- | --- | --- |
| K1 canonical JSON | `contract.CanonicalJson` | `write`, `parse`, `parseCanonical`, `writeLines`, `parseLines` (JSON Lines), `Limits.DEFAULT`, `Limits.OUTPUT` | `canonical-json.v1` | `CanonicalJsonTest` |
| K2 typed digests | `contract.TypedDigest`, `DigestDomain` | `of`, `ofCanonical`, `parse`, `wire` | — | `CanonicalJsonTest` |
| K8 outcomes | `contract.Outcome` (`Complete`, `Partial`, `Refused`), `Status`, `Critical` | `Outcome.refused`, `Critical.check` | — | `CanonicalJsonTest` |
| K3, SRC-02..04 spans | `span.TextItem`, `ByteSpan`, `ItemSpan`, `QuoteBinder`, `QuoteBinding`, `SearchForm`, `Graphemes`, `Units` | `TextItem.decode`, `QuoteBinder.bind`, `verifyReported`, `recheck` | — | `UnicodeFixtureTest` |
| SRC-01 manifest | `scope.SourceManifest`, `ManifestItem`, `Composition`, `Authorization`, `Processing`, `ContentRole`, `SourceSnapshot` | `SourceSnapshot.load`, `of`, `withItemText` | `manifest.v1` | `ProjectionTest` |
| K6 scope, EPI-03 | `scope.Scope`, `Projection`, `LocalIds` | `Scope.firstReading`, `retrospective`, `forAudience`; `Projection.project`, `prefix`, `digest` | `projection.v1` | `ProjectionTest`, `LeakMatrixTest` |
| K7, API-03 providers | `provider.ProviderPlan`, `Provider`, `ProviderDescriptor`, `ProviderCatalog`, `RulesAnalyzerProvider`, `TokenCounter`, `ExactBudget` | `ProviderPlan.core`, `with`, `trusting`, `resolve` | in run manifests | `ProviderAdmissionTest` |
| C-02 imports | `provider.ImportAdmission`, `ImportProvenance` | `exportBytes`, `provenanceFor`, `admit`, `readBookNlp` | — | `ProviderAdmissionTest` |
| K11 runs | `run.FirstReadingRun`, `RunManifest`, `RunReceipt`, `Environment`, `Workspace`, `ScopedCache` | `FirstReadingRun.run`, `writeJournalLines` | `run-manifest.v1`, `first-reading.v1`, `export.v1` | `LeakMatrixTest`, `FirstReadingRunScaleTest` |
| K9, REV-01 journal | `journal.JournalStore`, `AppendRequest`, `Commit`, `Receipt`, `Head`, `Entry`, `RecoveryReport`, `Cancellation` | `open`, `inspect`, `append`, `lookup`, `previewPurge`, `purge`, `recovery` | `journal-store.v2` | `JournalStoreTest`, `CrashCampaignTest` |
| AD-06 retention | `journal.JournalStore` (`PurgeMode`, `DependentPolicy`), `revision.Ledger` (`archive`, `decision.revoke`) | `previewPurge`, `purge`; `Ledger.target` | — | `RetentionTest` |
| API-01 migration | `journal.V1Migration` | `migrate`, `reverse` | `migration-receipt.v1` | `V1MigrationTest` |
| K5 alignment | `revision.Alignment` | `align`, `alignAll`, `alignThrough`, `relocate`, `counters` | — | `AlignmentTest` |
| K10, REV-03 ledger | `revision.Ledger`, `Topic`, `Premise`, `RevisionHistory` | `Ledger.decision`, `admit`, `scan`, `fold`, `decline`; `RevisionHistory.commit`, `lineage` | `decision.v2` | `LedgerTest`, `RevisionScenarioTest` |
| K12, INT-01 assessments | `assessment.RecordedReading`, `SealedAssessment`, `Assessments` | `RecordedReading.parse`; `Assessments.seal`, `store`, `present`, `gate` | `recorded-reading.v1`, `assessment.v1` | `AssessmentTest` |
| AD-02, INT-03, INT-06 interview | `assessment.AuthorInterview` | `open`, `agenda`, `current`, `answer`, `respond`, `ambiguous`, `skip`, `defer`, `close`, `closeTopic`, `reopen`, `stop`, `classify`, `idea`, `recall`, `feedback`, `burden` | journal kinds in `SCHEMAS.md` | `AuthorInterviewTest` |
| INT-04 direct correction | `assessment.IdentityCorrection` | `preview`, `confirm`, `undo`, `compare`, `apply`, `log` | `decision.v2` | `IdentityCorrectionTest` |
| Ontology, R1–R12, H10 | `ontology.OntRecord`, `Meta`, `Rid`, `OntologyStore`, `Reasoner`, `IdentityGraph`, `TemporalNetwork`, `EventIndex` | `OntologyStore.of`, `view`; `Reasoner.assess`, `infer`, `perspective`, `lie`; `IdentityGraph.with`, `sameAgent` | `ontology.v1` | `OntologyExamplesTest` |
| Performance | `bench.Lit002Benchmark` (in the 0.1.0 `bench` package) | `main` (`cold`, `warm`, `stress`) | `lit002-benchmark.v1` | `Lit002BenchmarkSmokeTest` |
| Demonstration | `cli.Main demo` | `java -jar literarynlp-0.2.0.jar demo [--dir d] [--keep]` | — | `MainTest`, consumer-v2 `PublicApiTest` |

## Results and statuses

Operations that can fail for reasons other than programming errors return `Outcome<T>`:

- `Complete(value)`;
- `Partial(value, missing, reason)`;
- `Refused(status, reason)`.

`Status` has eleven stable wire names (API-02): `NO_MATCH`, `UNKNOWN`, `AMBIGUOUS`, `CONFLICT`, `STALE`,
`OUT_OF_SCOPE`, `UNSUPPORTED`, `INVALID_INPUT`, `BUDGET_EXCEEDED`, `CANCELLED`, `PROVIDER_UNAVAILABLE`.
New values may be added in a minor version, so callers must handle an unknown value (the evolution
policy is in `Status`'s Javadoc).

## Module

```
module org.dynamisengine.literarynlp {
    requires java.management;      // since 0.1.0: benchmark memory and load counters
    // 0.1.0, unchanged: analysis, bench, booknlp, cast, cli, editorial, eval, events, interview, json,
    //                   reading, source, text
    // 0.2.0, added:     assessment, contract, journal, ontology, provider, revision, run, scope, span
    uses org.dynamisengine.literarynlp.provider.Provider;
}
```

The core has no runtime dependencies beyond the JDK. The consumer check verifies the module descriptor
from a separately built named module.
