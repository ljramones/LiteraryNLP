# LIT-002A coverage

This file maps each requirement CLAUDE-LIT-002A names (§3 F1–F5, LIT-R01 D2 and D3) to the tests that
demonstrate it. Every test listed runs in the default core build, with no model assets. The
LIT-002 coverage manifest ([docs/lit-002/COVERAGE.md](../lit-002/COVERAGE.md)) still covers the
LIT-002 capabilities, and all of its tests still run and pass.

## New and changed tests

| Requirement | Test | Positive | Negative or control |
| --- | --- | --- | --- |
| F1 retention, types, order | `ManifestExtensionsTest` | Nested objects, arrays, `null`, `false`, `""`, ±(2^53 − 1), mixed scripts, and two keys that are distinct only before normalisation all round trip | Duplicate keys, a BOM, malformed UTF-8, fractions and out-of-range numbers are refused, never coerced |
| F1 critical semantics | `ManifestExtensionsTest` | A known `critical: []` is accepted | Root and item `critical` declarations are refused as UNSUPPORTED |
| F1 integrity and order | `ManifestExtensionsTest` | A changed nested or hidden value changes the v2 digest | Reordered members and items leave it unchanged |
| F1 limits | `ManifestExtensionsTest` | Nesting at the exact limit and a 4 Mi string are accepted | One deeper, or one more character, is refused |
| F1 privacy | `ManifestExtensionsTest`, `LeakMatrixTest` (`manifest-extension` cell) | A visible change alters the projection | A hidden canary in an extension reaches no channel, at 1 and 16 workers |
| F1 compatibility | `ManifestExtensionsTest`, `Assessments` seal tests | A verified migration receipt lets a RC-digest recording seal | Without a receipt it is STALE; a changed defined member is STALE |
| F1 CLI and consumer | `ManifestCliTest`, consumer-v2 `PublicApiTest#manifestExtensionsRoundTripThroughThePublicApi` | Report, export and migrate | `--export` refuses an existing file |
| F2 determinism | `CliDeterminismTest`, `JournalLocaleTest`, `ApiIterationOrderTest`, `scripts/lit002a/capture-cli.sh` | Ten fresh JVMs, en-US and tr-TR, workers 1 and 16: one hash per output | `CanonicalJson` refuses an unordered collection |
| F3 policy | `HonorificPolicyTest` (6), `R01GenderAcceptanceTest` (4) | A pronoun is cited evidence, whichever way it points | 12 titles × 6 names change nothing; occupational, status, kinship and animal nouns give no gender; faithful mode and the CLI as well |
| F3 history | `EditorialChecksTest`, `EvaluationSuite` `pairsPolicyAware` | The policy-aware pairs score 29 of 30 | The frozen pairs are still scored (27 of 30, two documented PAIR-HONORIFIC differences) |
| F4 Orr/Kel | `OrrKelReferentTest`, `RopeJudgmentsTest`, demo 30/30 | A narrated sighting is a witness | Naming the referent creates no witness and no lie |
| F5 setting sensitivity | `SettingSensitivityTest` | The setting turns on travel and season findings | An empty setting has no travel findings; the first reading is unchanged by an approved alias |
| F5 opaque IDs | `OpaqueVisibleIdsTest`, `FirstReadingLeakageTest#entityIdsAreStableAcrossPrefixes` | Distinct keys give distinct `i` + 16-hex IDs | Hidden items, extensions, locators, the full digest and earlier insertions change no visible ID |
| D2 / K5 within-item moves | `WithinItemMoveTest` (13) | Moved to the end or the start gives MOVED; the ledger stays APPLIED and CLOSED with 0 notices | Negation, move plus negation, changed context, duplicates, an edit plus a fresh copy, and a pre-existing twin are never MOVED |
| D3 / CLM-05 | `R01GenderAcceptanceTest` | Halloran is FEMALE from "her" | X2 Mr and Mrs give identical results; the ferryman, the watchman and status titles have no gender |
| P2 equivalence | `IndexedChecksEquivalenceTest` (4) | Every indexed scan produced findings (coverage control) | Byte-identical to `ReferenceEditorialChecks` on fixtures, seeded books and adversarial inputs |
| LIT-003 limitations | `R01FindingsForLit003Test`, `WithinItemMoveTest#knownLimitationForLit003ARewordedAspectOpensANewTopic` | R01-A same-name control | Pinned current behaviour: same-name merge, reported speech, reworded aspect |

## Inherited invariants (F5)

Rechecked on invented, disposable stores (JUnit `@TempDir`). All pass in the final candidate build.

| Invariant | Tests |
| --- | --- |
| Prefix isolation: hidden suffix, extension, note, alias and preference changes | `LeakMatrixTest` (12 perturbations × 10 channels, workers 1 and 16, fresh JVMs in two locales), `ProjectionTest#hiddenChangesLeaveTheProjectionByteIdenticalAndVisibleChangesDoNot`, `FirstReadingLeakageTest#authorDecisionsNeverReachTheFirstReading` |
| Opaque visible IDs | `OpaqueVisibleIdsTest`, `FirstReadingLeakageTest#entityIdsAreStableAcrossPrefixes`, `ProjectionTest#restrictedAudiencesCannotTellWithheldFromAbsent` |
| Exact, grapheme-safe citations | `UnicodeFixtureTest` (10, including `decomposedCafeBindsOnlyAtWholeCharacters` and `zwjSequencesFlagsAndCrlfAreSingleCharacters`), `CitationRoundTripTest`, `ProjectionTest#everyAnalysisCitationMapsToVerifiedItemBytes` |
| Stable revision lineage | `AlignmentTest#aMovedParagraphAcrossItemsKeepsLineage`, `WithinItemMoveTest#r11AMovedToTheEndOfTheSameItemIsMoved`, `RevisionScenarioTest` |
| The four decision axes | `LedgerTest#editingChangesEvidenceAndApplicabilityButNeverAuthorityOrDiscussion`, `LedgerTest#revokeUndoAndSupersedeChangeOnlyAuthority`, `LedgerTest#onlyTheAuthorMayReopenAndClosureSurvivesRenamesAndRestarts` |
| One notice per meaningful transition | `LedgerTest#revisedClueKeepsTheDecisionRecomputesThePositionalClaimAndIssuesOneNotice`, `RevisionScenarioTest#splitMovePastTheRevealThenNegate`, `WithinItemMoveTest#r11TheDecisionSurvivesAnIntactMoveAndGoesStaleOnlyWhenNegated` |
| Distinct seal and delivery receipts | `AssessmentTest#theSealBindsEveryInputAndIsStable`, `AssessmentTest#presentingOneAssessmentNeverAcknowledgesAnother`, `AssessmentTest#aTamperedStoredAssessmentFailsItsSeal`, `JournalStoreTest#entryIdsAreStableAndReceiptsAreTyped` |
| Interview closure after restart | `AuthorInterviewTest#closureSurvivesAliasesRestartsAndRevisionsAndOnlyTheAuthorReopens`, `AuthorInterviewTest#skipDeferStopAndResumeAfterRestart` |
| Retry identity before stale-head rejection | `JournalStoreTest#anIdenticalRetryReturnsTheOriginalReceiptEvenAfterTheHeadMoved`, `JournalStoreTest#theSameKeyWithDifferentContentConflictsAndAStaleHeadConflicts`, `JournalStoreTest#aLostReplyIsAnsweredByTheRetryKeyWithoutADuplicate` |
| Archive and revoke | `LedgerTest#archiveRetainsAndAnUnresolvedSubjectSuspends`, `LedgerTest#revokeUndoAndSupersedeChangeOnlyAuthority` |
| Marked purge | `RetentionTest#aMarkedPurgeKeepsAContentFreeMarkerAndUnaffectedDecisionsSurvive`, `RetentionTest#anInterruptedPurgeRecoversOnRestartToEitherTheOldOrTheVerifiedNewGeneration` |
| Marker-free erasure | `RetentionTest#markerFreeErasureLeavesNoEntrySpecificTrace` |
| Fault and recovery | `CrashCampaignTest#aSeededCampaignOfAThousandTornRecordWritesNeverLosesAnAcknowledgedDecision`, `CrashCampaignTest#forcedKillsAtVaryingMomentsNeverLoseAnAcknowledgedDecision`, `JournalStoreTest#crashesBeforeAndAfterDurableAcknowledgmentRecoverAndTheRetryKeyAnswers` |
| A changed setting changes a permitted result | `SettingSensitivityTest` (two tests), and the 12 setting outputs in `scripts/equivalence/check.sh` |
