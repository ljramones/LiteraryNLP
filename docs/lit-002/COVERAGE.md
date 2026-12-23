# Coverage manifest (H7)

H7 asks that every mandatory capability have an executable positive, negative and, where it applies,
ambiguous or abstaining case. This manifest names them. Test names are JUnit classes and methods in
`literarynlp-core` unless marked otherwise. `TRACEABILITY.csv` maps them to the 07 matrix with the
status observed at the handoff commit.

## Kinds of evidence

| Kind | Where | What runs |
| --- | --- | --- |
| Regression suites | `mvn test` (core, 0.1.0 suites unchanged) | Unit and in-process integration tests, including the characterization of released 0.1.0 behaviour |
| Simulations | `journal.CrashCampaignTest` (seeded), `revision.RevisionScenarioTest` | 1,000 seeded torn-record writes; scripted revision histories |
| Real process tests | `journal.CrashCampaignTest` (`kill -9` of child JVMs at write boundaries; competing writer processes), `run.LeakMatrixTest` (two fresh JVMs in ROOT and Turkish locales), `scripts/consumer-check.sh` | Separate operating-system processes |
| Scripts | `scripts/consumer-check.sh`, `scripts/privacy-audit.sh`, `scripts/perf-campaign.sh`, `scripts/contracts/canonical_json_vectors.py` (independent oracle), `scripts/traceability.py` | Shell and Python, offline |
| Demonstration | `java -jar literarynlp-0.2.0.jar demo` | The nine acceptance steps, with one observable check each |
| Optional exclusions | `-Pburrtoken`, `-Ponnx`, `-Peval`; `booknlp.BookNlpImportTest` | Assumption-gated on local assets (llama.cpp vocabularies, ONNX model, OpenNLP models, BookNLP dev run). A skipped test is reported as unmeasured, never as passed |

## Capabilities

| Capability | Positive | Negative | Ambiguous or abstaining |
| --- | --- | --- | --- |
| K1 canonical JSON | `CanonicalJsonTest#acceptedVectorsEncodeToTheOraclesBytesAndDigest` | `#rejectedVectorsFailToParse`, `#validButNonCanonicalBytesAreRefusedWhereCanonicalFormIsRequired`, `#limitsAreCheckedBeforeAllocationAndOnWrite` | n/a (the canonical form is total) |
| K2 typed digests | `CanonicalJsonTest#domainSeparatedDigestsMatchTheOracle` | the same bytes in another domain give a different digest (same test) | n/a |
| K8 outcomes, critical extensions | `CanonicalJsonTest#statusesAreStableValuesWithAnEvolutionPolicy` | `#unknownCriticalSemanticsAreRefused`, `JournalStoreTest#unknownCriticalFormatsAreReadOnly` | `Outcome.Partial` used by `V1Migration.reverse` |
| K3 exact spans | `UnicodeFixtureTest#bothOccurrencesHaveTheSpecifiedByteRangesAndDerivedUnits`, `consumer-v2 PublicApiTest` | `#malformedInputAndSplitSurrogatesAreRefused`, `#decomposedCafeBindsOnlyAtWholeCharacters` | `#specificationFixtureSecondAIsAmbiguousWhenBare` |
| SRC-04 quote binding | `UnicodeFixtureTest#contextOrExplicitSelectionResolvesTheRepeatedQuotation` | `#noFalseExactQuoteAcrossTheAllowedPassageBoundary` | `#reportedOffsetsAreCheckedAndRepairsAndStalenessAreLabelled` |
| SRC-01 manifest, K6 scope | `ProjectionTest#aFirstReadingSeesVisibleProseAndAPermittedGapOnly` | `#manifestsRejectDuplicatesAndInconsistentStates`, `#aFailedMandatoryInputCannotYieldCompleteCoverage`, `#sourceDirectoriesLoadByteExactlyAndConfinePaths` | `#restrictedAudiencesCannotTellWithheldFromAbsent`, `#plannedAbsenceIsNotAFailureAndWithheldItemsAreInvisible` |
| H2 disclosure | `ProjectionTest#hiddenChangesLeaveTheProjectionByteIdenticalAndVisibleChangesDoNot` (visible half) | `LeakMatrixTest` (10 hidden perturbations × 10 channels), `FirstReadingLeakageTest#authorDecisionsNeverReachTheFirstReading` | demo step 1 (gap title and synopsis canaries) |
| K7 providers, C-02 imports | `ProviderAdmissionTest#plansSelectExactlyAndFallBackOnlyWhenListed`, `#theAdmittedPrefixIsIdenticalUnderAChangedEnding` | `#remoteProvidersAndInterpretationAreRefusedInTheCore`, `#aWholeBookImportIsRefusedAtAPrefixBeforeAnyOutputIsRead` | `#discoveryListsAnExtraJarButNeverSelectsItAndResultsAreUnchanged` |
| RET-02 exact budgets | `ProviderAdmissionTest#exactBudgetsNeedACompatibleCounterAndNeverEstimate` (compatible counter) | same test (no or incompatible counter refuses), `#theInputBudgetRefusesBeforeAnalysis` | n/a (budgets never estimate) |
| K11 reproduction | `LeakMatrixTest#twoFreshJvmsInRootAndTurkishLocalesAgreeByteForByte` | `#hiddenChangesLeaveEveryChannelByteIdenticalWithOneAndSixteenWorkers` | `bench.Lit002BenchmarkSmokeTest` (equal results across stores) |
| K9 journal | `JournalStoreTest#committedEntriesSurviveReopenInOrderWithAChainedHead`, `#anIdenticalRetryReturnsTheOriginalReceiptEvenAfterTheHeadMoved` | `#theSameKeyWithDifferentContentConflictsAndAStaleHeadConflicts`, `#oversizedOrNonCanonicalEntriesAreRefusedBeforeAnyWrite`, `#framingIsValidatedBeforeAllocation` | `#aDiskErrorDuringForceHasAnUnknownOutcomeAndRecovers`, `#aLostReplyIsAnsweredByTheRetryKeyWithoutADuplicate` |
| Recovery | `JournalStoreTest#crashesBeforeAndAfterDurableAcknowledgmentRecoverAndTheRetryKeyAnswers`, `CrashCampaignTest` | `#middleCorruptionOfAnAcknowledgedRecordMakesTheStoreReadOnly`, `#aMissingOrDamagedHeadIsAmbiguousAndReadOnly` | `#aTornTailIsQuarantinedPrivatelyAndReportedNeverSilentlyDropped`, `#damageAfterTheHeadIsAnIdentifiableTailButDamageToTheLastAcknowledgedRecordIsNot` |
| AD-06 retention | `RetentionTest#aMarkedPurgeKeepsAContentFreeMarkerAndUnaffectedDecisionsSurvive`, `#markerFreeErasureLeavesNoEntrySpecificTrace` | `#aPreviewListsTargetsDerivedNoticesAndDependentsAndRefusesWithoutAChoice`, `#completionIsRefusedWhileCleanupRemainsAndARestartFinishesIt` | `#anInterruptedPurgeRecoversOnRestartToEitherTheOldOrTheVerifiedNewGeneration` |
| v1 migration | `V1MigrationTest#migrationIsIdempotentAndRefusesASecondSource` (positive half) | same test (second source refused) | `#anInterruptedMigrationResumesWithoutDuplicates` |
| K5 alignment | `AlignmentTest#sameAndShiftedCarryByteExactSpansAfterNonAsciiInsertions`, `#aMovedParagraphAcrossItemsKeepsLineage` | `#aNegationIsAnEditNotAMatch`, `#deletedWhenNeitherTextNorContextSurvives`, `#anAnchorMustBelongToTheOldRevision` | `#aRepeatedAnchorIsAmbiguousAndTheOnlySurvivingTextualMatchIsNotBoundByText`, `#anAnchorDividedBetweenTwoItemsIsSplit`, `#anchorsFromSeparateParagraphsJoinedIntoOneAreMerged` |
| K10 ledger, REV-03 | `LedgerTest#editingChangesEvidenceAndApplicabilityButNeverAuthorityOrDiscussion`, `#revokeUndoAndSupersedeChangeOnlyAuthority` | `#onlyTheAuthorMayReopenAndClosureSurvivesRenamesAndRestarts` | `#archiveRetainsAndAnUnresolvedSubjectSuspends`, `RevisionScenarioTest#aRepeatedAnchorSuspendsAndADeclinedProposalIsNotOfferedAgain` |
| AD-01 notices | `RevisionScenarioTest#revisedClueKeepsTheDecisionRecomputesThePositionalClaimAndIssuesOneNotice` | `RevisionScenarioTest#punctuationInsertionDeletionAndANamesake` (no notice for an immaterial edit) | demo step 7 (retry gives no second notice) |
| K12 seal, INT-01 gate | `AssessmentTest#theSealBindsEveryInputAndIsStable` | `#theGateRefusesUntilAPresentedCompleteCurrentAssessmentExists`, `#aTamperedStoredAssessmentFailsItsSeal`, `#presentingOneAssessmentNeverAcknowledgesAnother` | `#aReadingCannotCiteTextOutsideItsScopeOrBeReusedForAnotherManifest` |
| AD-02, INT-03, INT-06 interview | `AuthorInterviewTest#oneQuestionAtATimeWithParaphrasesAndAliasesFolded`, `#everyKindOfResponseKeepsTheAuthorsClassificationAndNothingIsInferred` | wrong question, unknown alternative, rejection adopting a suggestion, non-author reopen (refusals in the same class) | `#exactFreeAnswersAndAnIgnoredEchoIsNeverApproval`, quarantined overlaps in `#closureSurvivesAliasesRestartsAndRevisionsAndOnlyTheAuthorReopens`, `#aCleanReadingCanEndWithoutAnyQuestion` |
| INT-04 identity correction | `IdentityCorrectionTest#thePreviewIsDisposableAndPredictsTheCommittedChange` | `#aPreviewOfAnOlderHeadMustBeRepeated` | `#preserveTheNamesakeRejectAnotherSuggestionAndShowContradictions` |
| H9 burden | `AuthorInterviewTest#burdenIsCountedFromTheJournalWithTheAuthorsVerdicts` | invalid verdicts refused (same test) | n/a (counts only) |
| R1–R12, H10 epistemics | `OntologyExamplesTest#mapReadingAndUnderstandingTheMapMakesTheInferenceAvailableAndAGroundMakesItActual` | `#mapWithoutAnAgentVisibleBridgeTheDangerCannotBeAttributedToSen`, `#letterCharactersAcquireNothingFromReaderOnlyNarration` | `#letterSenHeardOnlyTheFirstUnitAndBelievesItWithoutKnowledge`, `#aLieFindingNeedsContraryBeliefAndIntentNotMerelyAFalseStatement` |
| Identity graph | `OntologyExamplesTest#onlyReviewedSameAgentLinksCloseAndDistinctnessBlocksWithItsPath` | `#aTitlePassesToASuccessorWithoutIdentity` | `#aTransformationRecordsEachAspectSeparatelyAndNeverImpliesMemoryLoss` |
| Temporal network | `OntologyExamplesTest#temporalConstraintsReportContradictionsWithSourcesAndStayIncompleteBeyondTheBound` | contradictions with sources (same test) | incomplete beyond the bound (same test) |
| 0.1.0 compatibility | `characterization.ReleasedBehaviourTest`, all 0.1.0 suites | `examples/consumer` against the released jar and against 0.2.0 (`consumer-check.sh`) | n/a |
| Distribution and offline | `examples/consumer-v2` (`PublicApiTest`, module path, packaged CLI) | network denial with a positive control (`consumer-check.sh`) | `scripts/privacy-audit.sh` positive control (planted path, key and profile are found) |
