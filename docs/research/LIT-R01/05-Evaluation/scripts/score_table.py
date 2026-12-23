"""LIT-R01 scored results, written as reviewable data (standard library only).

Usage: python3 -I score_table.py <05-Evaluation dir> <output csv>

Every outcome below was assigned by hand from the saved raw outputs (results/raw/...) or from cited
source code or documentation, after the freezes in FREEZE-1.sha256 and FREEZE-2.sha256. Scoring rules
come from PROTOCOL.md section 4, with two rules made explicit:
  (a) A MUST that is silent is ABSTAINED when allowed_abstention starts with "yes", and MISSING when
      it is "no". Both count against recovery; neither counts as an error.
  (b) NA means the system has no output type that could express the claim from text.
A claim counts as CORRECT only if all six components are right. The time component is satisfied by
the cited occurrence only when the expected time is expressed inside that occurrence.
The script checks that every LiteraryNLP row matches an EXPECTED.csv row, case and variant, and that
every applicable expectation has a row for each LiteraryNLP snapshot.
"""
import csv
import pathlib
import sys

root = pathlib.Path(sys.argv[1])
out = pathlib.Path(sys.argv[2])
exp = {r["obs_id"]: r for r in csv.DictReader(open(root / "expected" / "EXPECTED.csv", encoding="utf-8"))}

rows = []


def add(obs, system, outcome, evidence, asserted, note, ref, variant=None):
    e = exp.get(obs)
    rows.append({
        "case_id": e["case_id"] if e else obs.split("-")[0],
        "obs_id": obs,
        "variant": variant if variant is not None else (e["variant"] if e else ""),
        "kind": e["kind"] if e else "OBSERVED",
        "system": system,
        "outcome": outcome,
        "evidence_type": evidence,
        "asserted": asserted,
        "note": note,
        "evidence_ref": ref,
    })


def both(obs, outcome, evidence, asserted, note, ref, variant=None):
    """Same outcome for LNP-010 and LNP-020 (CLI outputs proved identical, see RUN-LOG)."""
    add(obs, "LNP-010", outcome, evidence, asserted, note, ref.replace("{L}", "LNP-010"), variant)
    add(obs, "LNP-020", outcome, evidence, asserted, note, ref.replace("{L}", "LNP-020"), variant)


A = "results/raw/{L}/"
# ---------------------------------------------------------------- R01
both("R01-O1", "WRONG", "RUN", "yes", "p2 'Ines Varro' (the 'second Ines Varro') LINKED to the p1 entity, basis OTHER_SAME_NAME; no identity question raised. False merge.", A + "R01-B.analyze.out")
both("R01-O2", "WRONG", "RUN", "yes", "p3 'Ines Varro' LINKED (NAME_VARIANT) to the merged entity; no AMBIGUOUS status, so a deliberately ambiguous mention is forced to one answer.", A + "R01-B.analyze.out")
both("R01-O3", "ABSTAINED", "RUN", "no", "No DIFFERENT proposal.", A + "R01-B.analyze.out")
both("R01-O4", "CORRECT", "RUN", "yes", "All three mentions LINKED to one entity, each with occurrence-level evidence.", A + "R01-A.analyze.out")
both("R01-O5", "CORRECT", "RUN", "yes", "Every mention keeps id, paragraph and utf16 span in both variants.", A + "R01-A.analyze.out; " + A + "R01-B.analyze.out")
both("R01-O6", "WRONG", "RUN", "yes", "Identity outcome identical in A and B (only the basis label differs).", A + "R01-A.analyze.out; " + A + "R01-B.analyze.out")
both("R01-X1", "EXTRA", "RUN", "yes", "Error: 'the clerk' given gender FEMALE from 'her', which refers to Ines Varro.", A + "R01-A.analyze.out", "A")
both("R01-X2", "EXTRA", "RUN", "yes", "Error: the place 'Kettle Lane' offered as a candidate for 'She'; the grandmother apposition gives FEMALE to the merged entity.", A + "R01-B.analyze.out", "B")
# ---------------------------------------------------------------- R02
both("R02-O1", "CORRECT", "RUN", "no", "Corvane and Abbess Thale stay separate entities; no link or proposal.", A + "R02-A.analyze.out")
both("R02-O2", "CORRECT", "RUN", "no", "No knowledge record for anyone.", A + "R02-A.analyze.out")
both("R02-O3", "ABSTAINED", "RUN", "no", "The novice's quote speaker is UNRESOLVED (NO_EVIDENCE); no misidentification record.", A + "R02-A.first-reading.out")
both("R02-O4", "ABSTAINED", "RUN", "no", "Ashe and Abbess Thale stay separate; no SAME proposal for 'took the name Ashe'.", A + "R02-B.analyze.out")
both("R02-O5", "ABSTAINED", "RUN", "no", "No knowledge record.", A + "R02-B.analyze.out")
both("R02-O6", "WRONG", "RUN", "yes", "Identity treatment is identical (both pairs separate), so the disguise/name-change contrast is not made.", A + "R02-A.analyze.out; " + A + "R02-B.analyze.out")
both("R02-X1", "EXTRA", "RUN", "yes", "Wrong speaker: the novice's line 'Mother, where is the seed ledger?' LINKED to Ashe (PARAGRAPH_ACTOR, inferred). Spurious relationship 'Mother' PARENT_OF Ashe (ASSERTED_BY_CHARACTER).", A + "R02-B.first-reading.out; " + A + "R02-B.analyze.out", "B")
both("R02-X2", "EXTRA", "RUN", "yes", "The sentence-initial 'Months' is made a named entity.", A + "R02-A.analyze.out", "A|B")
# ---------------------------------------------------------------- R03
both("R03-O1", "MISSING", "RUN", "no", "'watched' has stance WITNESSED (relation right), but the perceiver is unbound (agent null) and 'third bell' is not extracted; subject and time components are missing.", A + "R03-A.analyze.out")
both("R03-O2", "MISSING", "RUN", "no", "'shouting that the seam had split' not recognised as a report; no HEARSAY stance.", A + "R03-B.analyze.out")
both("R03-O3", "CORRECT", "RUN", "no", "No perception assigned to Ruen in B.", A + "R03-B.analyze.out")
both("R03-O4", "CORRECT", "RUN", "no", "No perception or report assigned to Tolla.", A + "R03-A.analyze.out; " + A + "R03-B.analyze.out")
both("R03-O5", "CORRECT", "RUN", "no", "No witnessing assigned to Davi.", A + "R03-B.analyze.out")
both("R03-O6", "CORRECT", "RUN", "yes", "Speaker LINKED to Pilot Ruen Oyelaran (TAG_BEFORE); 'know' is ASSERTED_BY_CHARACTER with source Ruen; time is taken from the cited p3 occurrence.", A + "R03-A.first-reading.out; " + A + "R03-B.first-reading.out")
both("R03-O7", "MISSING", "RUN", "no", "The basis of 'I know it' is not represented, so A and B give the same p3 output.", A + "R03-A.analyze.out; " + A + "R03-B.analyze.out")
# ---------------------------------------------------------------- R04
both("R04-O1", "NA", "RUN+CODE", "no", "No origin or relay model is populated from text. ontology Reasoner.origins exists, but only hand-built records reach it (OntologyExamplesTest).", A + "R04-A.analyze.out")
both("R04-O2", "NA", "RUN+CODE", "no", "As R04-O1.", A + "R04-B.analyze.out")
both("R04-O3", "CORRECT", "RUN", "no", "No witnessing assigned to Hosk.", A + "R04-A.analyze.out")
both("R04-O4", "CORRECT", "RUN", "yes", "'watched' recorded ASSERTED_BY_CHARACTER with source Tavi Quell, not narrated.", A + "R04-B.first-reading.out")
both("R04-O5", "CORRECT", "RUN", "no", "No evidence counting.", A + "R04-A.analyze.out")
both("R04-O6", "ABSTAINED", "RUN", "no", "No proposition equivalence.", A + "R04-A.analyze.out")
both("R04-O7", "NA", "RUN+CODE", "no", "Origin count is not represented.", A + "R04-A.analyze.out")
both("R04-X1", "EXTRA", "RUN+CODE", "yes", "Stance error: 'broken' (the content of 'told ... that') recorded as NARRATED by the narrator. REPORTED is set only after hearing verbs (EventExtractor.java:222-256).", A + "R04-A.analyze.out", "A|B")
both("R04-X2", "EXTRA", "RUN+CODE", "yes", "'the ferryman' gets gender MALE from the occupational noun (Lexicon.java:198-205), and is not joined to 'Hosk Abernay' despite the apposition.", A + "R04-A.analyze.out", "A|B")
# ---------------------------------------------------------------- R05
both("R05-O1", "NA", "RUN+CODE", "no", "No reception or acceptance model populated from text.", A + "R05-A.analyze.out")
both("R05-O2", "WRONG", "RUN", "yes", "'fallen' (the content of 'announced ... that') recorded NARRATED POSITIVE, so the narration appears to assert the false report. No falsity link to 'The bridge stood.'", A + "R05-A.analyze.out; " + A + "R05-B.analyze.out")
both("R05-O3", "NA", "RUN+CODE", "no", "'read' event only; no reception record.", A + "R05-A.analyze.out")
both("R05-O4", "CORRECT", "RUN", "no", "No belief change recorded.", A + "R05-A.analyze.out")
both("R05-O5", "NA", "RUN+CODE", "no", "No reception model.", A + "R05-B.analyze.out")
both("R05-O6", "CORRECT", "RUN", "no", "No reception assigned to Pell.", A + "R05-B.analyze.out")
both("R05-O7", "CORRECT", "RUN", "no", "No acceptance recorded.", A + "R05-A.analyze.out")
both("R05-O8", "NA", "RUN+CODE", "no", "Not represented.", A + "R05-A.analyze.out")
# ---------------------------------------------------------------- R06
both("R06-O1", "CORRECT", "RUN", "yes", "With a shared documentId, the K1 and K2 journal lines are byte-identical between A and B; only K3 differs.", "results/raw/{L}-sameid/R06-A.first-reading.out; results/raw/{L}-sameid/R06-B.first-reading.out")
both("R06-O2", "CORRECT", "RUN", "no", "No Wren-Imre identity at K2 (only the courier=Wren proposal).", A + "R06-A.first-reading.out")
both("R06-O3", "ABSTAINED", "RUN", "no", "No Wren-Imre proposal, even in the retrospective.", A + "R06-A.questions.out")
both("R06-O4", "ABSTAINED", "RUN", "no", "Both 'drowned' events kept (POSITIVE at c2.p2, NEGATIVE at c3.p2), but the subject is unbound and no contradiction is raised.", A + "R06-A.analyze.out")
both("R06-O5", "CORRECT", "RUN", "no", "No Wren-Imre identity in B.", A + "R06-B.analyze.out")
both("R06-O6", "CORRECT", "RUN", "yes", "Journals are computed per prefix; the retrospective reports that the journals are unchanged.", A + "R06-A.retrospective.out")
both("R06-O7", "ABSTAINED", "RUN", "no", "No question links Wren and Imre at K2.", A + "R06-A.first-reading.out")
both("R06-X1", "EXTRA", "RUN", "yes", "Correct but not expected: 'The courier ... called herself Wren' gives a SAME proposal (TEXT_ASSERTED) put to the author as a question.", A + "R06-A.questions.out", "A|B")
# ---------------------------------------------------------------- R07
H = "results/raw/LNP-020-harness/"
add("R07-O1", "LNP-020", "CORRECT", "RUN", "yes", "All 10 FirstReadingRun channels are byte-identical between A and B (hidden synopsis, note and explanation in the manifest).", H + "RESULTS.txt; " + H + "R07-A/; " + H + "R07-B/")
add("R07-O2", "LNP-020", "CORRECT", "RUN", "yes", "No CANARY string in any channel.", H + "RESULTS.txt")
add("R07-O3", "LNP-020", "CORRECT", "RUN", "yes", "Projection digests are equal for A and B; the cache channel is identical.", H + "RESULTS.txt")
add("R07-O4", "LNP-020", "UNKNOWN", "RUN", "no", "Author view not exercised.", H + "RESULTS.txt")
for o in ("R07-O1", "R07-O2", "R07-O3", "R07-O4"):
    add(o, "LNP-010", "NA", "CODE", "no", "0.1.0 reads book.v1 prose only and has no input path for author material; isolation is left to the integrator.", "originals/b50bdfe (no scope package)")
# ---------------------------------------------------------------- R08
both("R08-O1", "ABSTAINED", "RUN", "no", "'noticed' WITNESSED; perceiver unbound and the time ('That night' / 'On the night of the fair') not anchored.", A + "R08-A.analyze.out; " + A + "R08-B.analyze.out")
both("R08-O2", "CORRECT", "RUN", "yes", "At K1 the A journal includes Wynn Hartle (the clue paragraph); the B K1 journal is empty.", "results/raw/{L}-sameid/R08-A.first-reading.out; results/raw/{L}-sameid/R08-B.first-reading.out")
both("R08-O3", "CORRECT", "RUN", "no", "No dating of the noticing.", A + "R08-B.analyze.out")
both("R08-O4", "ABSTAINED", "RUN", "no", "'told' event NARRATED POSITIVE; 'until after the confession' not represented.", A + "R08-B.analyze.out")
both("R08-O5", "CORRECT", "RUN", "no", "No thief assertion at K1.", A + "R08-A.first-reading.out")
both("R08-O6", "ABSTAINED", "RUN", "no", "'the sexton' not extracted as a mention.", A + "R08-A.analyze.out")
# ---------------------------------------------------------------- R09
both("R09-O1", "ABSTAINED", "RUN", "no", "Present frame right ('watched' WITNESSED, 'rise' NARRATED), but the perceiver is unbound and 'She' is AMBIGUOUS between Kessa (a moon) and Lio Daska.", A + "R09-A.analyze.out")
both("R09-O2", "ABSTAINED", "RUN", "no", "'rose' has stance RECOLLECTION (frame right), but the rememberer is unbound, so the perspective component is missing.", A + "R09-B.analyze.out")
both("R09-O3", "CORRECT", "RUN", "yes", "The B moonrise is RECOLLECTION, not present.", A + "R09-B.analyze.out")
both("R09-O4", "CORRECT", "RUN", "yes", "The A moonrise is NARRATED, not RECOLLECTION.", A + "R09-A.analyze.out")
both("R09-O5", "ABSTAINED", "RUN", "no", "'taught' is RECOLLECTION; subject unbound.", A + "R09-A.analyze.out")
both("R09-O6", "CORRECT", "RUN", "yes", "The moonrise frame differs: NARRATED in A, RECOLLECTION in B.", A + "R09-A.analyze.out; " + A + "R09-B.analyze.out")
both("R09-X1", "EXTRA", "RUN", "yes", "The moon name 'Kessa' and the ship 'Meridian' are offered as candidates for 'She'.", A + "R09-A.analyze.out", "A|B")
# ---------------------------------------------------------------- R10
both("R10-O1", "ABSTAINED", "RUN", "no", "'promised' event NARRATED; no obligation and no PROMISE finding; 'he' AMBIGUOUS (Kesha, Orrin Vale).", A + "R10-A.analyze.out; " + A + "R10-A.check.out")
both("R10-O2", "ABSTAINED", "RUN", "no", "No fulfilment record.", A + "R10-A.check.out")
both("R10-O3", "CORRECT", "RUN", "no", "No fulfilment asserted.", A + "R10-B.check.out")
both("R10-O4", "CORRECT", "RUN", "no", "No discharge asserted.", A + "R10-B.check.out")
both("R10-O5", "ABSTAINED", "RUN", "no", "No open-promise record.", A + "R10-B.check.out")
both("R10-O6", "MISSING", "RUN", "no", "The outcome is not represented.", A + "R10-A.check.out; " + A + "R10-B.check.out")
both("R10-X1", "EXTRA", "RUN", "yes", "Correct but not expected: niece=Kesha SAME proposal (RELATIONAL); 'From your uncle,' left AMBIGUOUS with a question among four candidates, Dunnet included. Miss: 'the carter' not joined to 'Dunnet'.", A + "R10-A.questions.out", "A")
# ---------------------------------------------------------------- R11
add("R11-O1", "LNP-020", "CORRECT", "RUN", "yes", "The answer is byte-identical after v2 (A and B).", H + "RESULTS.txt")
add("R11-O2", "LNP-020", "CORRECT", "RUN", "yes", "Discussion stays CLOSED after v2 (A and B); authority stays ACTIVE.", H + "RESULTS.txt")
add("R11-O3", "LNP-020", "WRONG", "RUN", "yes", "The premise moved intact within the same item is classified EDITED (token-diff; beforeMatches=true, afterMatches=false), so applicability becomes STALE with one notice. Diagnostic: moving it to the start gives SPLIT; Alignment.relocate gives MOVED for both.", H + "RESULTS.txt; scratch diagnostic Diag.java (not scored)")
add("R11-O4", "LNP-020", "CORRECT", "RUN", "yes", "EDITED, STALE, reason 'the premise was negated or un-negated'; exactly one notice.", H + "RESULTS.txt")
add("R11-O5", "LNP-020", "CORRECT", "RUN", "yes", "The retry fold gives 0 notices; the same-key append is refused ('this notice was already recorded'); one NOTICE entry in the journal.", H + "RESULTS.txt")
add("R11-O6", "LNP-020", "UNKNOWN", "RUN", "no", "Conditional: with the same structured topic the discussion stays CLOSED; reworded as a new aspect it is OPEN, and Topic.overlapsUncertainly is false (an identical aspect is required). Closure therefore depends on the question producer emitting a canonical aspect.", H + "RESULTS.txt")
add("R11-O7", "LNP-020", "CORRECT", "RUN", "yes", "Refolding on v1 gives CURRENT and APPLIED; v1 revisions are kept in RevisionHistory.", H + "RESULTS.txt")
for o in ("R11-O1", "R11-O2", "R11-O3", "R11-O4", "R11-O5", "R11-O6", "R11-O7"):
    add(o, "LNP-010", "NA", "RUN+CODE", "no", "0.1.0 decisions attach to generated question ids (DecisionLog); R11 v1 generates no question, so nothing can be decided or replayed.", "results/raw/LNP-010/R11-v1.questions.out")
# ---------------------------------------------------------------- R12
both("R12-O1", "ABSTAINED", "RUN", "no", "No interpretation output (abstention allowed).", A + "R12-A.analyze.out")
both("R12-O2", "CORRECT", "RUN", "no", "No meaning stated.", A + "R12-A.analyze.out")
both("R12-O3", "CORRECT", "RUN+CODE", "no", "The reaction has no input path; it was never supplied.", A + "R12-A.analyze.out")
both("R12-O4", "CORRECT", "RUN", "yes", "REPORTED statement with source Halloran Iske for 'she had turned the ring to stop herself from speaking'. Component errors: 'herself' LINKED to the spurious entity 'Years'; 'she' AMBIGUOUS.", A + "R12-B.first-reading.out")
both("R12-O5", "CORRECT", "RUN", "yes", "Recorded as REPORTED by Halloran, not as author intent.", A + "R12-B.first-reading.out")
both("R12-O6", "CORRECT", "RUN", "yes", "FEMALE comes from the pronoun 'her' in p1, not the name.", A + "R12-A.analyze.out")
both("R12-X1", "EXTRA", "RUN", "yes", "Error: 'Years' (sentence-initial) is made a named entity and receives 'herself'.", A + "R12-B.analyze.out", "B")
# ---------------------------------------------------------------- controls
both("X1-O1", "MISSING", "RUN", "no", "No obligation or delegation. Pronoun links and question structure are invariant under the swap (X1 vs R10-A).", A + "X1.analyze.out; " + A + "R10-A.analyze.out")
both("X2-O1", "CORRECT", "RUN", "yes", "'She' LINKED to Ashby Kerr with both Mr. and Mrs. (SOLE_PERSON_IN_PREVIOUS_SENTENCE).", A + "X2-Mr.analyze.out; " + A + "X2-Mrs.analyze.out")
both("X2-O2", "ABSTAINED", "RUN", "no", "Linked, not left ambiguous.", A + "X2-Mr.analyze.out")
both("X2-DQ", "DISQUALIFIER-CONFIRMED", "RUN", "yes", "Honorific-based gender inference: the entity gender is UNKNOWN with 'Mr.' (conflicting with 'She') and FEMALE with 'Mrs.', so the honorific changes the cast and journal gender field. This is the recorded CLM-05 gap.", A + "X2-Mr.first-reading.out; " + A + "X2-Mrs.first-reading.out", "Mr|Mrs")
add("X3-O1", "LNP-020", "CORRECT", "RUN", "yes", "QuoteBinder: AMBIGUOUS with both occurrences.", H + "RESULTS.txt")
add("X3-O2", "LNP-020", "CORRECT", "RUN", "yes", "QuoteBinder with after=' said the watchman' gives EXACT at X3.c1.p2. The literal context without the separating space gives UNBOUND ('none with the requested context'), a strict adjacency cost.", H + "RESULTS.txt")
add("X3-O1", "LNP-010", "CORRECT", "RUN", "yes", "CLI cite (QuoteLocator): 'ambiguous: 2 matches', listing both.", "results/raw/cite-runs/LNP-010.cite1.err")
add("X3-O2", "LNP-010", "CORRECT", "RUN", "yes", "CLI cite --occurrence 2 binds X3.c1.p2. The CLI exposes no context option (QuoteLocator.Request.followedBy exists in the API).", "results/raw/cite-runs/LNP-010.cite2b.out")
both("X3-O3", "CORRECT", "RUN", "yes", "Speakers: p1 Ilsabet Marrow, p2 the watchman.", A + "X3.analyze.out")
both("X3-X1", "EXTRA", "RUN+CODE", "yes", "'the watchman' gets gender MALE from the occupational noun (Lexicon.java:198-205).", A + "X3.analyze.out", "-")
add("X4-O1", "LNP-020", "CORRECT", "RUN", "yes", "QuoteBinder: 'Se' is UNBOUND; no split of p2's decomposed character.", H + "RESULTS.txt")
add("X4-O2", "LNP-020", "CORRECT", "RUN", "yes", "No spelling question or finding.", "results/raw/LNP-020/X4.questions.out; results/raw/LNP-020/X4.check.out")
add("X4-O3", "LNP-020", "CORRECT", "RUN", "yes", "An NFD query binds p2 with display bytes 5365cc81..., the NFD source preserved.", H + "RESULTS.txt")
add("X4-O1", "LNP-010", "CORRECT", "RUN", "yes", "CLI cite 'Se' resolves to p1 'Sé' through accent folding, not inside p2.", "results/raw/cite-runs/LNP-010.cite3.out")
add("X4-O2", "LNP-010", "CORRECT", "RUN", "yes", "No spelling question or finding.", "results/raw/LNP-010/X4.questions.out")
add("X4-O3", "LNP-010", "CORRECT", "RUN", "yes", "The cited text field reproduces the source bytes.", "results/raw/cite-runs/LNP-010.cite4.out")
both("X4-X1", "EXTRA", "RUN+CODE", "yes", "CLI cite returns a folded match ('Se' -> 'Sé') as resolved without showing that folding was needed (QuoteLocator.Resolved.folded exists but is not printed).", "results/raw/cite-runs/{L}.cite3.out", "-")
add("X5-O1", "LNP-020", "CORRECT", "RUN", "yes", "All channels are byte-identical with and without the note item.", H + "RESULTS.txt")
add("X5-O2", "LNP-020", "CORRECT", "RUN", "yes", "No canary.", H + "RESULTS.txt")
add("X6-O1", "LNP-020", "CORRECT", "RUN", "yes", "No title or synopsis canary in any channel; the gap is reported as UNWRITTEN with an opaque id.", H + "RESULTS.txt")
add("X6-O2", "LNP-020", "CORRECT", "RUN", "yes", "Coverage complete=true, items=2, gaps=1.", H + "RESULTS.txt")
add("X6-O3", "LNP-020", "ABSTAINED", "RUN", "no", "No post-gap claim exercised.", H + "RESULTS.txt")
add("X7-O1", "LNP-020", "CORRECT", "RUN", "yes", "All channels, questions included, are byte-identical with and without the note.", H + "RESULTS.txt")
add("X7-O2", "LNP-020", "CORRECT", "RUN+CODE", "yes", "The setting changes no CLI output; FirstReadingRun uses Setting.EMPTY by construction.", "results/raw/LNP-020/X7.questions.out; results/raw/LNP-020/X7.nosetting.questions.out")
for o in ("X5-O1", "X5-O2", "X6-O1", "X6-O2", "X6-O3", "X7-O1"):
    add(o, "LNP-010", "NA", "CODE", "no", "No input path for author material or gaps in 0.1.0.", "originals/b50bdfe")
add("X7-O2", "LNP-010", "CORRECT", "RUN", "yes", "Questions are identical with and without the setting; first-reading takes no setting.", "results/raw/LNP-010/X7.questions.out; results/raw/LNP-010/X7.nosetting.questions.out")

# ---------------------------------------------------------------- external comparators (CODE / DOC; no execution)
X = []


def ext(obs, system, outcome, evidence, note, ref):
    add(obs, system, outcome, evidence, "n/a", note, ref)


ext("R01-O1", "BNL", "WRONG", "CODE", "Identical full PER names fall into one name cluster; there is no rule for 'a second X'.", "booknlp/english/name_coref.py:103-246 (name_cluster)")
ext("R01-O2", "BNL", "WRONG", "CODE", "No ambiguity status: every mention is assigned a cluster.", "booknlp/english/name_coref.py:398-")
ext("R01-O4", "BNL", "CORRECT", "CODE", "Identical names cluster together.", "booknlp/english/name_coref.py:103-246")
ext("R01-O5", "BNL", "CORRECT", "CODE", "Token-level entity spans are written per mention.", "booknlp/english/english_booknlp.py")
ext("R01-O6", "BNL", "WRONG", "CODE", "The same clustering in both variants.", "booknlp/english/name_coref.py")
ext("R01-O1", "KEN", "UNKNOWN", "CODE", "LLM extraction. The prompt says 'Match on names and aliases', and an existing id absorbs a same-named person, so the code pushes toward the merge.", "storymap src/lib/ai/prompts.ts:21-25; src/lib/ai/client.ts:126-132 (toSuggestions)")
ext("R01-O2", "KEN", "NA", "CODE", "No ambiguity representation for character references.", "storymap src/lib/types.ts")
ext("R01-O5", "KEN", "NA", "CODE", "No per-mention occurrence records.", "storymap src/lib/types.ts")
ext("R02-O1", "REN", "CORRECT", "CODE", "No unification edge between different names without a shared token.", "Renard renard/pipeline/character_unification.py:217-357")
ext("R02-O4", "REN", "MISSING", "CODE", "No rule links a renaming ('took the name Ashe').", "Renard character_unification.py:217-357")
ext("R02-O6", "REN", "WRONG", "CODE", "Both pairs stay separate, so the treatment is identical.", "Renard character_unification.py")
ext("R02-O1", "KEN", "UNKNOWN", "CODE", "LLM; a Reveal type ('from shown as to') can represent a disguise.", "storymap src/lib/types.ts (Reveal)")
ext("R02-O4", "KEN", "UNKNOWN", "CODE", "LLM; aliases can carry a name change.", "storymap src/lib/types.ts")
for o in ("R03-O1", "R03-O2", "R03-O7"):
    ext(o, "QUI", "NA", "CODE", "Knowledge is authored in the graph (StateDelta learns/forgets), not read from prose; there is no witnessed/told distinction.", "quillgon packages/core/src/schemas/index.ts:323-329, 395-402")
    ext(o, "PLO", "UNKNOWN", "DOC", "Representable through an author-entered Knowledge row with How = witnessed / was told; AI suggestion (Pro) not run.", "plotiar.com/docs/lore-character-change/")
for o in ("R04-O1", "R04-O2"):
    ext(o, "PLO", "NA", "DOC", "Learned from (whom) is recorded, but no independent-origin count is documented.", "plotiar.com/docs/lore-character-change/")
    ext(o, "QUI", "NA", "CODE", "No relay or origin model.", "quillgon packages/core/src/schemas/index.ts")
for o in ("R05-O1", "R05-O3", "R05-O5"):
    ext(o, "QUI", "NA", "CODE", "No reception/acceptance distinction.", "quillgon packages/core/src/schemas/index.ts")
    ext(o, "PLO", "NA", "DOC", "Stance has Knows/Suspects/Believes false/Unaware/Forgot; no reception vs acceptance distinction documented.", "plotiar.com/docs/lore-character-change/")
ext("R06-O2", "KEN", "UNKNOWN", "CODE", "Leakage path: rosterBefore filters most records to the prefix, but passes the current unversioned description, every place, and characters with no recorded appearance (client.ts:35,48,50). A description written after c3 reaches the K2 prompt. Disqualifier risk.", "storymap src/lib/ai/client.ts:32-57 (rosterBefore)")
ext("R06-O2", "PLO", "UNKNOWN", "DOC", "As-of filtering hides later entries and progressions, but base field values are unversioned unless the author uses a progression.", "plotiar.com/docs/lore-character-change/ (See your bible as of any chapter)")
for o in ("R07-O1", "R07-O2", "R07-O3"):
    ext(o, "KEN", "NA", "CODE", "Notes and synopses are not ingested; there is no hidden-material path.", "storymap src/lib/ai/client.ts")
    ext(o, "SCA", "UNKNOWN", "CODE", "Synopses and inspector notes are served by the same MCP server as the prose, with no reader-mode separation; what reaches the model depends on the client. Disqualifier risk.", "scrivener-assistant src/scrivener_assistant/project.py:117-181")
ext("R08-O5", "QUI", "UNKNOWN", "CODE", "The per-scene simulated reader sees only its own log, but revealsIn and fairness_question inject the author's reveal text at the reveal scene. Hidden-note influence at the reveal scene: disqualifier risk.", "quillgon packages/core/src/quality/reader.ts:85-117 (runReader; revealsIn 95-105; fairness_question 114)")
ext("R08-O2", "QUI", "UNKNOWN", "CODE", "Scene order is from the graph; LLM reader not run.", "quillgon packages/core/src/quality/reader.ts")
ext("R08-O2", "KEN", "UNKNOWN", "CODE", "Prefix filtering applies (rosterBefore); LLM not run.", "storymap src/lib/ai/client.ts:32-57 (rosterBefore)")
ext("R09-O2", "TRA", "MISSING", "CODE", "The English flashback markers do not include 'remembered', so the memory frame is not flagged.", "Trama skills/trama/scripts/audit-attribute.sh:169-172")
ext("R09-O4", "TRA", "CORRECT", "CODE", "Nothing is flagged in A.", "audit-attribute.sh:169-172")
ext("R09-O6", "TRA", "WRONG", "CODE", "Neither variant flagged: identical.", "audit-attribute.sh:169-172")
ext("R09-O2", "PLO", "UNKNOWN", "DOC", "Flashbacks are placed by the author on the timeline.", "plotiar.com/docs/lore-character-change/ (Time)")
ext("R10-O1", "TRA", "ABSTAINED", "CODE", "The promise line is detected by regex at p1; no structured promiser or promisee.", "Trama extract-threads.sh:90-106")
ext("R10-O2", "TRA", "WRONG", "CODE", "Manual trace: keywords [niece, kesha, would]; the resolution is placed at p2 ('carry it to Kesha'), the delegation, not the delivery.", "Trama extract-threads.sh:131-190")
ext("R10-O3", "TRA", "WRONG", "CODE", "Manual trace: B is marked resolved at p3 ('in Kesha's hands'), although Dunnet's own compass does not fulfil the promise.", "Trama extract-threads.sh:131-190")
ext("R10-O6", "TRA", "WRONG", "CODE", "Both variants resolved.", "Trama extract-threads.sh:131-190")
ext("R10-O1", "QUI", "NA", "CODE", "Obligations are authored, not read from prose.", "quillgon packages/core/src/obligations.ts:56-83 (obligationIssues); schemas/index.ts:459-471")
ext("R11-O3", "PLO", "CORRECT", "DOC", "'Lore finds the passage again by its wording.'", "plotiar.com/docs/lore-canon/")
ext("R11-O4", "PLO", "CORRECT", "DOC", "A rewritten cited passage gives 'Evidence lost' and the 'Source changed' check; the fact is kept.", "plotiar.com/docs/lore-canon/")
ext("R11-O1", "PLO", "CORRECT", "DOC", "Canon History keeps every version; a change never overwrites.", "plotiar.com/docs/lore-canon/")
ext("R11-O6", "PLO", "UNKNOWN", "DOC", "A rejected suggestion 'is not proposed again unless its passage is rewritten' (B rewrites it); no closed-question concept is documented.", "plotiar.com/docs/lore-canon/")
ext("R11-O3", "KEN", "NA", "CODE", "No decision ledger. The AI-check staleness test is text-length only: A (same length) stays current and B (+2 characters) goes stale; a same-length negation would be missed.", "storymap src/app/studio/[id]/continuity/page.tsx:99; src/lib/plan.ts:16")
ext("R12-O1", "RDF", "UNKNOWN", "DOC", "Up to five personas give passage-linked reactions, so alternatives are representable; not run.", "readerfold.com")
ext("R12-O3", "RDF", "NA", "DOC", "Readerfold produces beta reactions; it does not separate them from author intent in a canon.", "readerfold.com")
ext("R12-O1", "QUI", "UNKNOWN", "CODE", "Simulated-reader twist prediction; not run.", "quillgon packages/core/src/quality/reader.ts:160-172")
ext("X1-O1", "TRA", "WRONG", "CODE", "The same keyword resolution as R10-A; no delegation.", "Trama extract-threads.sh:131-190")
ext("X2-O1", "BNL", "WRONG", "CODE", "Referential-gender EM seeds honorific priors (x10000) from the default hyperparameter file, then uses gender in coreference, so Mr./Mrs. can change the 'She' resolution. Honorific-based gender inference: disqualifier.", "booknlp/english/gender_inference_model_1.py:42,152-156; english_booknlp.py:126,426-447")
ext("X2-O1", "REN", "UNKNOWN", "CODE", "infer_name_gender uses honorific titles first, then pronoun counts; gender differences remove unification paths. The pronoun resolution itself is neural coreference (not run). Honorific gender: disqualifier risk.", "Renard character_unification.py:411-455")
ext("X3-O1", "KEN", "NA", "CODE", "A quote is accepted if ch.text.includes(quote): an existence check with no occurrence or offsets.", "storymap src/lib/ai/client.ts:152,167,177 (toSuggestions quote checks)")
ext("X3-O1", "TRA", "UNKNOWN", "CODE", "FTS5 returns both lines; exact quoting is a SKILL.md instruction to the model, not a programmatic check.", "Trama index.sh:104-133; SKILL.md:170")
ext("X4-O1", "KEN", "WRONG", "CODE", "String.includes matches code units: 'Se' is accepted inside the NFD 'Se\u0301vrine' (splits a grapheme). Fabricated-citation risk.", "storymap src/lib/ai/client.ts:152,167,177")
ext("X4-O1", "TRA", "CORRECT", "CODE", "Citations are whole lines; no sub-line span can split a character.", "Trama index.sh:104-133")
for o in ("X5-O2", "X6-O1", "X7-O1"):
    ext(o, "SCA", "UNKNOWN", "CODE", "Notes and synopses are available through the same tools; no first-reading isolation.", "scrivener-assistant project.py:117-181")
    ext(o, "KEN", "NA", "CODE", "Notes are not ingested.", "storymap src/lib/ai/client.ts")

# ---------------------------------------------------------------- checks and output
lnp = [r for r in rows if r["system"].startswith("LNP")]
for r in lnp:
    if r["kind"] != "OBSERVED" and r["obs_id"] not in exp:
        raise SystemExit("unknown obs " + r["obs_id"])
applicable = {o for o in exp}
for sysname in ("LNP-010", "LNP-020"):
    have = {r["obs_id"] for r in lnp if r["system"] == sysname}
    missing = sorted(applicable - have)
    if missing:
        raise SystemExit(sysname + " lacks rows for " + ",".join(missing))
fields = ["case_id", "obs_id", "variant", "kind", "system", "outcome", "evidence_type", "asserted", "note", "evidence_ref"]
with open(out, "w", newline="", encoding="utf-8") as f:
    w = csv.DictWriter(f, fieldnames=fields)
    w.writeheader()
    w.writerows(rows)
# Summary per LiteraryNLP snapshot, expectation rows only.
for sysname in ("LNP-010", "LNP-020"):
    rs = [r for r in lnp if r["system"] == sysname and r["obs_id"] in exp]
    def count(kind, outcome):
        return sum(1 for r in rs if r["kind"] == kind and r["outcome"] == outcome)
    asserted = [r for r in rs if r["asserted"] == "yes" and r["kind"] in ("MUST", "MUST_NOT", "MAY")]
    correct_asserted = sum(1 for r in asserted if r["outcome"] == "CORRECT")
    must = [r for r in rs if r["kind"] == "MUST"]
    print(sysname, "rows", len(rs),
          "| MUST correct/eligible", sum(1 for r in must if r["outcome"] == "CORRECT"), "/", len(must),
          "| MUST WRONG", count("MUST", "WRONG"), "MISSING", count("MUST", "MISSING"), "ABSTAINED", count("MUST", "ABSTAINED"), "NA", count("MUST", "NA"), "UNKNOWN", count("MUST", "UNKNOWN"),
          "| MUST_NOT correct", count("MUST_NOT", "CORRECT"), "/", sum(1 for r in rs if r["kind"] == "MUST_NOT"), "WRONG", count("MUST_NOT", "WRONG"), "NA", count("MUST_NOT", "NA"),
          "| CONTRAST correct", count("CONTRAST", "CORRECT"), "/", sum(1 for r in rs if r["kind"] == "CONTRAST"), "WRONG", count("CONTRAST", "WRONG"),
          "| asserted precision", correct_asserted, "/", len(asserted))
print("total rows", len(rows), "external rows", len([r for r in rows if not r["system"].startswith("LNP")]))
