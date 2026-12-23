#!/usr/bin/env python3
"""Fills the LIT-002 columns of the requirements traceability matrix (07).

    python3 -I scripts/traceability.py <07-Requirements-Traceability.csv> [out.csv]

Status of a row with tests is derived from the surefire reports in every module's
target/surefire-reports (and examples/*/target): Passed when every named test class or
method ran and passed, Failed when any failed or errored, Unmeasured when a named test did
not run. Rows that rest on a command carry the status observed when the command was last
run (recorded in COMMANDS below with its evidence file). Rows for later increments are
"Deferred to LIT-0NN". A Partial or Deferred status is never upgraded by passing tests.

The output repeats only ID, type, milestone and suite from 07; read the requirement text in 07.
"""
import csv
import glob
import os
import sys
import xml.etree.ElementTree as ET

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

# Commands with their last observed result and evidence (updated when they are run).
COMMANDS = {
    "demo": ("java -jar literarynlp-core/target/literarynlp-0.2.0.jar demo", "Passed",
             "docs/lit-002/EVIDENCE.md#demo"),
    "consumers": ("scripts/consumer-check.sh", "Passed", "docs/lit-002/EVIDENCE.md#consumers"),
    "network": ("scripts/consumer-check.sh (sandbox-exec network denial with positive control)", "Passed",
                "docs/lit-002/EVIDENCE.md#network-denial"),
    "perf": ("scripts/perf-campaign.sh", "Passed", "docs/lit-002/PERFORMANCE.md"),
    "privacy": ("scripts/privacy-audit.sh v0.1.0 HEAD", "Passed", "docs/lit-002/EVIDENCE.md#privacy"),
    "build": ("mvn -o clean verify -Pburrtoken,onnx,eval (isolated repository)", "Passed",
              "docs/lit-002/EVIDENCE.md#final-build"),
    "docs": ("docs/lit-002/SCHEMAS.md, MIGRATION-AND-RECOVERY.md, GUIDE.md", "Passed", "review"),
}

# id -> (tests, commands, fixed status or None, evidence)
M = {
    # ---------------------------------------------------------------- architecture decisions
    "AD-01": (["LedgerTest", "RevisionScenarioTest",
               "AuthorInterviewTest#closureSurvivesAliasesRestartsAndRevisionsAndOnlyTheAuthorReopens"], ["demo"], None,
              "One notice per applicability transition, deduplicated by key and retry-safe; reopen is author-only; "
              "demo step 7 records exactly one notice for move + negate."),
    "AD-02": (["AuthorInterviewTest"], [], None,
              "current() yields a single question; answer, skip, defer, stop and resume across restarts."),
    "AD-04": (["AssessmentTest"], ["demo"], "Deferred to LIT-003",
              "Gate, seal and presentation receipt delivered and passing; a live complete literary assessment is LIT-003."),
    "AD-05": (["ProviderAdmissionTest#remoteProvidersAndInterpretationAreRefusedInTheCore"], ["network"],
              "Deferred to LIT-003", "Core proven inference-free and offline; live local-model reading is LIT-003."),
    "AD-06": (["RetentionTest", "V1MigrationTest#erasureRewritesTheMigrationReceiptWithoutTheSourceDigest"], ["demo"], None,
              "Archive, revoke, marked purge and marker-free erasure on independent copies; erased bytes absent from "
              "every managed file (demo step 9). External backups are outside the guarantee (documented)."),
    # ---------------------------------------------------------------- source
    "SRC-01": (["ProjectionTest"], ["demo"], None,
               "Manifest fields, sequences, independent composition/authorization/processing, visible gaps only, "
               "provisional keys, moves separate from edits."),
    "SRC-02": (["UnicodeFixtureTest", "CitationRoundTripTest",
                "ReleasedBehaviourTest#citationsCarryThreeOffsetUnitsForTheSpecificationFixture", "PublicApiTest"], [], None,
               "Byte-exact spans with UTF-16 and code-point conversions; golden Unicode bytes checked from the consumer."),
    "SRC-03": (["UnicodeFixtureTest#decomposedCafeBindsOnlyAtWholeCharacters",
                "UnicodeFixtureTest#emptyParagraphsMixedScriptsAndBomArePreserved",
                "UnicodeFixtureTest#reportedOffsetsAreCheckedAndRepairsAndStalenessAreLabelled"], [], None,
               "Search forms separate from original bytes; collapsed positions reported as ambiguous."),
    "SRC-04": (["UnicodeFixtureTest#contextOrExplicitSelectionResolvesTheRepeatedQuotation",
                "UnicodeFixtureTest#specificationFixtureSecondAIsAmbiguousWhenBare",
                "UnicodeFixtureTest#noFalseExactQuoteAcrossTheAllowedPassageBoundary",
                "UnicodeFixtureTest#reportedOffsetsAreCheckedAndRepairsAndStalenessAreLabelled"], [], None,
               "One match binds, none UNBOUND, several AMBIGUOUS until context or selection; repairs labelled."),
    "SRC-05": (["ProjectionTest#hiddenChangesLeaveTheProjectionByteIdenticalAndVisibleChangesDoNot", "LeakMatrixTest",
                "CanonicalJsonTest#domainSeparatedDigestsMatchTheOracle"], [], None,
               "Keys, revisions and occurrences separate; prefix IDs depend on visible inputs only."),
    # ---------------------------------------------------------------- claims and epistemics
    "CLM-01": (["OntologyExamplesTest"], [], None,
               "Typed records carry producer, version, origin, grounds and dependencies; relays add no independent "
               "witness (bounded typed examples)."),
    "CLM-02": (["OntologyExamplesTest"], [], None,
               "Polarity, modality, discourse, evidence direction and workflow are separate typed attributes."),
    "CLM-03": (["OntologyExamplesTest#absenceOfARouteIsQualifiedWhenUnwrittenMaterialIsInScope",
                "OntologyExamplesTest#temporalConstraintsReportContradictionsWithSourcesAndStayIncompleteBeyondTheBound"], [],
               "Deferred to LIT-005", "Open-world behaviour shown in bounded examples; full suite Q05 is LIT-005."),
    "CLM-04": (["OntologyExamplesTest#onlyReviewedSameAgentLinksCloseAndDistinctnessBlocksWithItsPath",
                "OntologyExamplesTest#aTitlePassesToASuccessorWithoutIdentity",
                "OntologyExamplesTest#aTransformationRecordsEachAspectSeparatelyAndNeverImpliesMemoryLoss",
                "IdentityCorrectionTest"], [], "Partial",
               "Typed: same, distinct, possible alias (proposal), title succession, transformation, disguise, collective. "
               "Impersonation, embodiment, reincarnation, shared body, joined minds and narrative parallel: LIT-003 (Q04)."),
    "CLM-05": (["ReleasedBehaviourTest#renamingACharacterLeavesGenderOutputUnchanged", "NameExtensionControlsTest",
                "OntologyExamplesTest#pronounEvidenceIsKeptPerSpeakerAndNoRecordCarriesGender"], [], "Deferred to LIT-003",
               "Name-policy controls begun; honorific gender cue remains a recorded gap of the rules analyzer."),
    "EPI-03": (["LeakMatrixTest", "FirstReadingLeakageTest",
                "ProviderAdmissionTest#aWholeBookImportIsRefusedAtAPrefixBeforeAnyOutputIsRead",
                "ProviderAdmissionTest#theAdmittedPrefixIsIdenticalUnderAChangedEnding"], ["demo"], None,
               "The eligible subset is built before analysis; 10 perturbations x 10 channels, 1/16 workers, two locales."),
    "EPI-04": (["ProjectionTest#theAuthorViewCanIncludeNotesAndWithheldItems",
                "ProjectionTest#restrictedAudiencesCannotTellWithheldFromAbsent"], [], "Deferred to LIT-005",
               "First-reading, retrospective, author and restricted scopes exist; the four-view epistemic suite is LIT-005."),
    # ---------------------------------------------------------------- interview
    "INT-01": (["AssessmentTest"], ["demo"], None,
               "Gate needs a complete sealed literary assessment and a matching durable presentation receipt, checked after "
               "restart; prefix, partial and evidence reports refused; direct corrections stay available (demo 3-5)."),
    "INT-03": (["AuthorInterviewTest", "IdentityCorrectionTest", "LedgerTest#revokeUndoAndSupersedeChangeOnlyAuthority"],
               [], None,
               "All eleven responses; free text and answers outside the suggestions; concerns stated by the author only; "
               "silence after a suggested classification is never approval."),
    "INT-04": (["IdentityCorrectionTest"], ["demo"], None,
               "Preview on a disposable branch with direct effect, conflicts, unchanged evidence and uncertainty; commit "
               "against the previewed head; a moved head needs a fresh preview; undo compensates."),
    "INT-06": (["AuthorInterviewTest#closureSurvivesAliasesRestartsAndRevisionsAndOnlyTheAuthorReopens",
                "RevisionScenarioTest", "FirstReadingLeakageTest#authorDecisionsNeverReachTheFirstReading"], ["demo"],
               "Partial",
               "Closure by canonical topic across aliases, restarts, revisions and a new reader; quarantine; one notice. "
               "Coaching filter: no coaching exists before LIT-003."),
    # ---------------------------------------------------------------- API and provider
    "API-01": (["CanonicalJsonTest", "V1MigrationTest", "JournalStoreTest#unknownCriticalFormatsAreReadOnly",
                "FirstReadingRunScaleTest#journalsStreamAsJsonLinesIdenticalToTheJournalChannel",
                "LedgerTest#anOptionalExtensionMemberSurvivesTheJournalRoundTripAndIsIgnoredByTheFold"], ["docs"],
               "Partial",
               "Versioned schemas, canonical JSON Lines for large results (journals streamed per boundary), stable "
               "wire names, bounded inputs, golden fixtures, typed IDs, fail-closed critical extensions, migration "
               "tool and compatibility tests. Optional members survive in journal records. Gap: the source manifest "
               "(an author input the library never writes back) ignores unknown optional members, so its canonical "
               "form and digest omit them."),
    "API-02": (["CanonicalJsonTest#statusesAreStableValuesWithAnEvolutionPolicy", "ProviderAdmissionTest"], [], None,
               "Eleven stable wire statuses; a missing provider yields PROVIDER_UNAVAILABLE, never a clean result."),
    "API-03": (["ProviderAdmissionTest"], [], None,
               "Explicit plans, descriptors, authorized subsets and limits; providers never receive decisions."),
    # ---------------------------------------------------------------- revision
    "REV-01": (["JournalStoreTest", "CrashCampaignTest", "V1MigrationTest", "RetentionTest",
                "IdentityCorrectionTest#aPreviewOfAnOlderHeadMustBeRepeated"], [], None,
               "Durable reference store with truncation, duplicate, interrupted-write, migration and concurrent-preview "
               "cases; recovers through the last committed boundary and reports tails."),
    "REV-02": (["RevisionScenarioTest", "AlignmentTest"], ["perf"], None,
               "Full scoped recomputation is the only path; namesakes, moved clues and changed scopes covered; no index."),
    "REV-03": (["LedgerTest", "RevisionScenarioTest"], [], None, "Four independent axes."),
    "REV-04": (["ProviderAdmissionTest#remoteProvidersAndInterpretationAreRefusedInTheCore"], ["network", "privacy"], None,
               "No network code in the core; packaged CLI runs under OS network denial; outgoing history audited."),
    "REV-05": (["RetentionTest", "ProjectionTest", "LeakMatrixTest"], ["demo"], None,
               "Scope applied before analysis and before emission (export channel); retention, purge and rebuild."),
    "RET-02": (["ProviderAdmissionTest#exactBudgetsNeedACompatibleCounterAndNeverEstimate",
                "ProviderAdmissionTest#theInputBudgetRefusesBeforeAnalysis"], [], None,
               "Exact budgets require a compatible counter over the serialized request; no estimation."),
    "QA-01": (["ReleasedBehaviourTest", "Lit002BenchmarkSmokeTest"], ["perf"], "Partial",
              "Regression (characterization) and long-form stress sets frozen with seeds; the sealed confirmation set "
              "with an independent curator belongs to LIT-003."),
    # ---------------------------------------------------------------- contracts
    "K1": (["CanonicalJsonTest"], [], None, "Independent Python oracle vectors."),
    "K2": (["CanonicalJsonTest#domainSeparatedDigestsMatchTheOracle"], [], None, "Domain-separated SHA-256."),
    "K3": (["UnicodeFixtureTest"], [], None, "Half-open byte ranges; grapheme-safe quotes."),
    "K4": (["FirstReadingLeakageTest#entityIdsAreStableAcrossPrefixes", "ProjectionTest",
            "OntologyExamplesTest#twoSimilarEventsShareALookupKeyButStayDistinctUnlessAlignedCompatibly"], [], "Partial",
           "Scope-local item IDs and typed record IDs; occurrence-level referent IDs for live readers: LIT-003 (Q04)."),
    "K5": (["AlignmentTest"], [], None, "All eight alignment results with proof and lineage."),
    "K6": (["ProjectionTest", "LeakMatrixTest"], [], None, "Scope binds the projection; keys reveal no paths or totals."),
    "K7": (["ProviderAdmissionTest"], [], None, "Discovery lists only."),
    "K8": (["CanonicalJsonTest#statusesAreStableValuesWithAnEvolutionPolicy",
            "CanonicalJsonTest#unknownCriticalSemanticsAreRefused"], [], None, "Typed outcomes."),
    "K9": (["JournalStoreTest", "CrashCampaignTest"], [], None, "Framed journal with recovery generations."),
    "K10": (["LedgerTest"], [], None, "Decision subject, premises, axes, topics, notice keys."),
    "K11": (["LeakMatrixTest"], [], None, "Run manifest with JDK and Unicode versions; timings in the receipt only."),
    "K12": (["AssessmentTest"], [], None, "Seal binds kind, revision, scope, reader, settings, coverage, content."),
    # ---------------------------------------------------------------- hazards
    "H1": (["UnicodeFixtureTest", "ProjectionTest#everyAnalysisCitationMapsToVerifiedItemBytes", "CitationRoundTripTest"],
           [], None, "Every citation validates on authorized exact bytes."),
    "H2": (["LeakMatrixTest", "FirstReadingLeakageTest"], ["demo"], None, "Zero observed leaks."),
    "H3": (["IdentityCorrectionTest", "OntologyExamplesTest#pronounEvidenceIsKeptPerSpeakerAndNoRecordCarriesGender",
            "ReleasedBehaviourTest#renamingACharacterLeavesGenderOutputUnchanged",
            "AuthorInterviewTest#exactFreeAnswersAndAnIgnoredEchoIsNeverApproval"], [], None,
           "No silent identity approval, no name-based gender, no promotion of a model echo."),
    "H4": (["AlignmentTest", "LedgerTest", "RevisionScenarioTest"], ["perf"], None,
           "Deterministic replay; canonical results equal across observations; no optimization exists to compare."),
    "H5": (["AuthorInterviewTest", "IdentityCorrectionTest"], ["demo"], None,
           "Closure, rejection, undo, correction and ambiguity survive restart; demo checks the source is unchanged."),
    "H6": ([], ["network", "consumers"], None, "Packaged consumer and CLI pass with the network denied."),
    "H7": (["*"], ["docs"], None, "Coverage manifest lists positive, negative and ambiguous cases per capability."),
    "H8": ([], ["build", "consumers", "privacy"], None, "Clean build, compatibility, dependency and privacy reports."),
    "H9": (["AuthorInterviewTest#aCleanReadingCanEndWithoutAnyQuestion",
            "AuthorInterviewTest#burdenIsCountedFromTheJournalWithTheAuthorsVerdicts"], [], "Partial",
           "No quota and no repeated closed topics; burden counters instrumented; value measurement is LIT-004 (Q17)."),
    "H10": (["OntologyExamplesTest"], [], None, "Perspective violations are reported with their kind."),
    # ---------------------------------------------------------------- reviews
    "OPUS-01": (["OntologyExamplesTest#twoSimilarEventsShareALookupKeyButStayDistinctUnlessAlignedCompatibly"], [], None, ""),
    "OPUS-02": (["RevisionScenarioTest#splitMovePastTheRevealThenNegate", "LedgerTest"], ["demo"], None, ""),
    "OPUS-03": (["LeakMatrixTest", "ProviderAdmissionTest#aWholeBookImportIsRefusedAtAPrefixBeforeAnyOutputIsRead"],
                ["demo"], None, ""),
    "OPUS-04": (["AuthorInterviewTest#aCleanReadingCanEndWithoutAnyQuestion",
                 "AuthorInterviewTest#burdenIsCountedFromTheJournalWithTheAuthorsVerdicts"], [], None, ""),
    "OPUS-10": ([], ["perf"], None, "Stage timings under matched conditions in PERFORMANCE.md."),
    "A-01": (["AssessmentTest#theGateRefusesUntilAPresentedCompleteCurrentAssessmentExists"], ["demo"], None,
             "Core alone: evidence available, U13 unavailable (demo step 3)."),
    "A-05": (["ProviderAdmissionTest#exactBudgetsNeedACompatibleCounterAndNeverEstimate"], [], None, ""),
    "A-07": ([], ["perf"], None, "Warm p95 and time per stage recorded; no index introduced."),
    "B-01": (["OntologyExamplesTest#letterSenHeardOnlyTheFirstUnitAndBelievesItWithoutKnowledge",
              "OntologyExamplesTest#letterTheCancellationHasOneDocumentaryOriginDespiteTheRelays"], [], None, ""),
    "B-02": (["AssessmentTest"], ["demo"], None, "Demo step 4: restart after sealing alone keeps the interview blocked."),
    "B-03": (["OntologyExamplesTest#aTitlePassesToASuccessorWithoutIdentity"], [], None,
             "Occurrence, agent, role and tenure are separate records; successive holders receive different information."),
    "B-04": (["LedgerTest", "RevisionScenarioTest"], ["demo"], None, "Repeated folds and retries give one notice."),
    "B-05": (["FirstReadingLeakageTest#authorDecisionsNeverReachTheFirstReading", "LeakMatrixTest"], [], "Partial",
             "Author decisions and answers never reach reader inputs; author profiles and coaching are LIT-008."),
    "C-01": (["RevisionScenarioTest", "AlignmentTest"], [], None, "Seven edit classes keep discussion state."),
    "C-02": (["ProviderAdmissionTest#aWholeBookImportIsRefusedAtAPrefixBeforeAnyOutputIsRead"], ["demo"], None,
             "Untrusted generators refused even with matching input IDs."),
    "C-03": (["UnicodeFixtureTest#decomposedCafeBindsOnlyAtWholeCharacters"], [], None, ""),
    "C-04": (["JournalStoreTest#anIdenticalRetryReturnsTheOriginalReceiptEvenAfterTheHeadMoved",
              "RetentionTest#anInterruptedPurgeRecoversOnRestartToEitherTheOldOrTheVerifiedNewGeneration"], ["demo"], None,
             ""),
    "C-05": (["LeakMatrixTest"], [], None, "Two fresh JVMs in ROOT and Turkish locales; 1 and 16 workers."),
    "C-06": (["AssessmentTest#presentingOneAssessmentNeverAcknowledgesAnother"], ["demo"], None,
             "Wrong-revision acknowledgment never enables an interview (demo step 7)."),
    "C-07": ([], ["perf"], None, "No optimization shipped; canonical results equal across all observations."),
    "C-08": (["ProviderAdmissionTest#discoveryListsAnExtraJarButNeverSelectsItAndResultsAreUnchanged"], ["network"], None,
             ""),
    "D-01": (["AssessmentTest#theSealBindsEveryInputAndIsStable"], ["demo"], None,
             "Recorded readings carry kind RECORDED and the seal marks replay; never presented as new inference."),
    "D-04": (["ProjectionTest#plannedAbsenceIsNotAFailureAndWithheldItemsAreInvisible",
              "ProjectionTest#aFailedMandatoryInputCannotYieldCompleteCoverage"], ["demo"], None, ""),
    "D-05": (["AuthorInterviewTest#oneQuestionAtATimeWithParaphrasesAndAliasesFolded",
              "AuthorInterviewTest#skipDeferStopAndResumeAfterRestart"], [], None, ""),
    "D-06": (["AuthorInterviewTest#exactFreeAnswersAndAnIgnoredEchoIsNeverApproval"], [], None, ""),
    # ---------------------------------------------------------------- suites
    "Q01": (["ReleasedBehaviourTest", "PublicApiTest"], ["consumers"], None,
            "0.1.0 consumer against 0.1.0 and 0.2.0; v2 consumer; migration inventory in MIGRATION-AND-RECOVERY.md."),
    "Q02": (["UnicodeFixtureTest", "AlignmentTest", "CitationRoundTripTest"], [], None, ""),
    "Q03": (["LeakMatrixTest", "FirstReadingLeakageTest", "ProviderAdmissionTest"], ["demo"], None, ""),
    "Q07": (["AlignmentTest", "LedgerTest", "RevisionScenarioTest"], ["demo"], None, ""),
    "Q08": (["JournalStoreTest", "CrashCampaignTest", "RetentionTest", "V1MigrationTest"], [], None, ""),
    "Q09": (["AssessmentTest"], ["demo"], None,
            "No reader, partial, sealed only, presented, wrong revision, resumed, stopped; the recorded reading needs no "
            "extractor."),
    "Q10": (["AuthorInterviewTest", "IdentityCorrectionTest"], ["demo"], None, ""),
    "Q12": (["LeakMatrixTest"], ["perf", "network", "consumers"], None, ""),
    "Q16": ([], ["privacy", "build", "consumers"], None, ""),
    "Q18": (["RetentionTest", "V1MigrationTest#erasureRewritesTheMigrationReceiptWithoutTheSourceDigest"], ["demo"], None,
            "Retries cannot restore removed data (retry mappings for removed records are cleaned)."),
    # ---------------------------------------------------------------- later suites with LIT-002 foundations
    "Q04": (["OntologyExamplesTest#onlyReviewedSameAgentLinksCloseAndDistinctnessBlocksWithItsPath", "IdentityCorrectionTest"],
            [], "Deferred to LIT-003", "Bounded typed and recorded examples pass in 0.2.0."),
    "Q05": (["OntologyExamplesTest"], [], "Deferred to LIT-005", "Bounded typed examples (letter, map, rope) pass in 0.2.0."),
    "Q06": (["OntologyExamplesTest#temporalConstraintsReportContradictionsWithSourcesAndStayIncompleteBeyondTheBound",
             "OntologyExamplesTest#twoSimilarEventsShareALookupKeyButStayDistinctUnlessAlignedCompatibly"], [],
            "Deferred to LIT-004", "Bounded typed examples pass in 0.2.0."),
    "Q11": (["ProviderAdmissionTest"], [], "Deferred to LIT-003", "Explicit selection, no fallback, exact budgets pass."),
    "Q13": (["ReleasedBehaviourTest#renamingACharacterLeavesGenderOutputUnchanged", "NameExtensionControlsTest"], [],
            "Deferred to LIT-003", "Name-policy controls begun."),
    "Q17": (["AuthorInterviewTest#burdenIsCountedFromTheJournalWithTheAuthorsVerdicts"], [], "Deferred to LIT-004",
            "Burden counters instrumented."),
    "RET-04": (["AssessmentTest"], ["demo"], "Deferred to LIT-003",
               "No-model baseline and recorded replay delivered; a qualified local model path is LIT-003."),
    "INT-02": (["AuthorInterviewTest#oneQuestionAtATimeWithParaphrasesAndAliasesFolded"], [], "Deferred to LIT-003",
               "Order by recorded priority only; real ranking is LIT-003."),
    "LAN-06": (["ProviderAdmissionTest"], [], "Deferred to LIT-003", "Plans declare provider capabilities."),
    "OPUS-09": (["ReleasedBehaviourTest#renamingACharacterLeavesGenderOutputUnchanged"], [], "Deferred to LIT-003", ""),
    "U10": (["AuthorInterviewTest"], [], "Deferred to LIT-010", "Recall of decisions, alternatives and reasons exists."),
    "U12": (["IdentityCorrectionTest"], [], "Deferred to LIT-010", "Disposable preview branch exists for identity."),
}


def outcomes():
    """test class simple name -> {method: ok}, from every surefire report."""
    res = {}
    pats = [os.path.join(ROOT, "*", "target", "surefire-reports", "TEST-*.xml"),
            os.path.join(ROOT, "examples", "*", "target", "surefire-reports", "TEST-*.xml"),
            os.path.join(ROOT, ".work", "*", "target", "surefire-reports", "TEST-*.xml")]
    for pat in pats:
        for f in glob.glob(pat):
            root = ET.parse(f).getroot()
            for tc in root.iter("testcase"):
                cls = tc.get("classname", "").rsplit(".", 1)[-1]
                tags = {ch.tag for ch in tc}
                ok = "fail" if tags & {"failure", "error"} else "skip" if "skipped" in tags else "pass"
                name = tc.get("name", "").split("(")[0]
                prev = res.setdefault(cls, {}).get(name)
                if prev != "fail":
                    res[cls][name] = ok
    return res


def status_of(tests, res):
    """Passed only when every named test ran and passed; a skipped (assumption-gated) test is not a pass."""
    if tests == ["*"]:
        allv = [v for c in res.values() for v in c.values()]
        if not allv:
            return "Unmeasured", 0
        if "fail" in allv:
            return "Failed", len(allv)
        return "Passed", sum(1 for v in allv if v == "pass")
    n = 0
    worst = "Passed"
    for t in tests:
        cls, _, meth = t.partition("#")
        if cls not in res:
            return "Unmeasured", n
        vals = [res[cls].get(meth)] if meth else list(res[cls].values())
        if None in vals:
            return "Unmeasured", n
        if "fail" in vals:
            return "Failed", n
        if "skip" in vals:
            worst = "Unmeasured"
        n += sum(1 for v in vals if v == "pass")
    return worst, n


def main():
    src = sys.argv[1]
    out = sys.argv[2] if len(sys.argv) > 2 else os.path.join(ROOT, "docs", "lit-002", "TRACEABILITY.csv")
    with open(src, encoding="utf-8-sig", newline="") as fh:
        rows = list(csv.DictReader(fh))
    res = outcomes()
    counts = {}
    with open(out, "w", encoding="utf-8", newline="") as fh:
        w = csv.writer(fh, lineterminator="\n")
        w.writerow(["ID", "Type", "First milestone", "Suite", "Status", "Test or command", "Evidence or exception"])
        for r in rows:
            rid, ms = r["ID"], r["First milestone"]
            if rid in M:
                tests, cmds, fixed, ev = M[rid]
                st, n = status_of(tests, res) if tests else ("Passed", 0)
                for c in cmds:
                    cst = COMMANDS[c][1]
                    if cst != "Passed" and st == "Passed":
                        st = cst
                if fixed and st == "Passed":
                    st = fixed
                elif fixed and st != "Passed":
                    st = st + " (" + fixed + ")"
                refs = ["*all suites*" if t == "*" else t for t in tests] + [COMMANDS[c][0] for c in cmds]
                evid = ev
                if n:
                    evid = (evid + " " if evid else "") + f"[{n} test cases]"
                for c in cmds:
                    evid += f" [{COMMANDS[c][2]}]"
                w.writerow([rid, r["Type"], ms, r["Suite"], st, "; ".join(refs), evid.strip()])
            elif ms != "LIT-002":
                st = "Deferred to " + ms
                w.writerow([rid, r["Type"], ms, r["Suite"], st, "", "Planned for " + ms + "; not part of LIT-002."])
            else:
                st = "Unmapped"
                w.writerow([rid, r["Type"], ms, r["Suite"], st, "", "NO MAPPING"])
            counts[st.split(" (")[0] if not st.startswith("Deferred") else "Deferred"] = counts.get(
                st.split(" (")[0] if not st.startswith("Deferred") else "Deferred", 0) + 1
    print(out)
    print(", ".join(f"{k} {v}" for k, v in sorted(counts.items())), f"(total {len(rows)})")
    lit2 = [r for r in rows if r["First milestone"] == "LIT-002"]
    print("LIT-002 rows:", len(lit2), "mapped:", sum(1 for r in lit2 if r["ID"] in M))


if __name__ == "__main__":
    main()
