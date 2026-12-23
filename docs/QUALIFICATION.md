# Qualification

How LiteraryNLP 0.1.0 was measured, what the scores are, and what changed after the held-out run and
after the independent release qualification (section 5).
Every number below comes from a JSON report in `reports/qualification/`; raw counts are given with
their denominators.

## 1. Order of work

1. **Fixtures frozen before tuning.** Commit `4c053c9` ("Freeze qualification fixtures before
   implementation") holds two invented stories with labels, segmentation cases and 30 paired
   controls. `fixtures/FIXTURE-HASHES.txt` lists their sha256, and every evaluation report repeats
   the hashes it ran against (`fixtureHashes`). Check: `shasum -a 256 -c fixtures/FIXTURE-HASHES.txt`.
2. **Development on the dev story only** (`fixtures/dev/lantern-ferry`, 4 chapters).
3. **Core frozen for the confirmation run.** Commit `fba2453` ("core library frozen for the
   confirmation run"). The held-out story (`fixtures/confirmation/salt-clerk`) was then scored once.
   That output is preserved byte for byte as `reports/qualification/confirmation-first-run.json`
   (sha256 `687255a8…abbcb`) and is never regenerated.
4. **Post-first-run fixes** (section 4), each a general rule with its own new positive and negative
   control. The confirmation story is **no longer held out** after this step, so its post-fix
   scores (`confirmation-post-fix.json`) are shown beside the first run, never in its place.

Gold labels are read only by the scorers in `org.dynamisengine.literarynlp.eval` and by the tests.
The one place in the main code that opens a `*.labels.json` file is `eval/EvaluationSuite.java`, and
no extraction package (`source`, `text`, `cast`, `events`, `editorial`, `reading`, `interview`)
imports `eval`. (Other uses of the word "labels" in the core are display names of characters.)

## 2. Scores

`dev` = development story; `conf 1st` = confirmation first run (frozen code, preserved);
`conf now` = confirmation after the section 4 fixes.

### Segmentation (sentence boundaries)

| | dev | conf 1st | conf now |
|---|---:|---:|---:|
| LiteraryNLP: cases fully right | 25/25 | 22/23 | 23/23 |
| LiteraryNLP: boundaries emitted (gold) | 45 (45) | 43 (42) | 42 (42) |
| Regex baseline: cases fully right | 16/25 | 15/23 | 15/23 |

### Cast: mentions (cautious mode)

| | dev | conf 1st | conf now |
|---|---:|---:|---:|
| Gold mentions, span matched | 64/64 | 51/51 | 51/51 |
| Linked | 63 | 50 | 50 |
| **Linked to the wrong character** | **0** | **6** | **0** |
| Left ambiguous (truth among candidates) | 1 (1) | 1 (1) | 1 (1) |
| Same-person pairs: correct / emitted (gold) | 142/142 (255) | 111/139 (162) | 118/118 (162) |

The first run's six wrong links were "Mr. Lind" joined to Greta Lind, and the cook Rui and her
apposition joined to the harbourmaster Rui Okada (4 mentions); "Oscar Lind" went with "Mrs. Lind".

### Dialogue: speakers

| | dev | conf 1st | conf now |
|---|---:|---:|---:|
| Quotes (gold) | 25 | 17 | 17 |
| Correct | 24 | 11 | 15 |
| **Wrong** | **0** | **2** | **0** |
| Abstained (truth among candidates) | 0 | 3 (3) | 1 (1) |
| Gold "text does not say": abstained | 1/1 | 1/1 | 1/1 |
| Nearest-name baseline: correct / wrong | 15 / 9 | 9 / 7 | 13 / 3 |
| Addressees TP / FP / FN | 7 / 0 / 3 | 2 / 0 / 2 | 2 / 0 / 2 |

The baseline changes between the two confirmation columns because it uses the cautious cast's
name links; its rule did not change.

### Events, dates and editorial checks

| | dev | conf 1st | conf now |
|---|---:|---:|---:|
| Event triggers found | 18/18 | 16/18 | 16/18 |
| Polarity / modality correct | 18/18, 18/18 | 16/16, 16/16 | 16/16, 16/16 |
| Stance correct (wrong) | 17/18 (1) | 14/16 (2) | 14/16 (2) |
| Subject correct / wrong / abstained | 14 / 0 / 4 | 14 / 1 / 1 | 14 / 0 / 2 |
| Event time correct (abstained) | 5/5 (0) | 5/6 (1) | 6/6 (0) |
| Dates found, kind correct | 13/13, 13/13 | 12/16, 12/12 | 12/16, 12/12 |
| Temporal checks (travel, age, season, era) | 5/6 | 4/7 | 6/7 |
| … after the author answers the spelling question | 6/6 | 4/7 | 6/7 |
| Promise outcomes | 2/2 | 0/2 | 0/2 |
| Spelling candidates found; must-not-flag violations | 1/1; 0/3 | 1/1; 0/3 | 1/1; 0/3 |
| Relationships found (emitted) | 3/3 (3) | 1/3 (2) | 1/3 (1) |
| Revelations recognised | 1/1 | 0/1 | 0/1 |
| Ambiguities kept open | 4/4 | 2/4 | 3/4 |

### Properties (must hold everywhere)

| Property | dev | conf 1st | conf now | Test |
|---|---|---|---|---|
| Identity proposals approved without the author | 0 of 7 | 0 of 3 | 0 of 8 | `DecisionReplayTest`, evaluator |
| Entities merged inside the analysis | 0 | 0 | 0 | evaluator |
| Exact citation round trip (UTF-16, code points, UTF-8) | all | all | all | `CitationRoundTripTest` |
| Future leakage into first-reading journals | 0 | 0 | 0 | `FirstReadingLeakageTest` |
| Deterministic replay (same log → same state) | yes | | | `DecisionReplayTest` |
| Corrections preserved across re-analysis | yes | | | `DecisionReplayTest` |
| Source edit: affected decisions STALE, unrelated ACTIVE | yes | | | `DecisionReplayTest` |
| Paired controls passed | 29/30 | 29/30 | 29/30 | `EditorialChecksTest` |
| An always-abstaining system fails the controls | yes | | | `EditorialChecksTest` |

The failing pair is `PAIR-PRONOUN a`, which needs a given-name gender lexicon; the library
deliberately has none (a name does not establish gender), so it abstains there.

## 3. Misses still open on the confirmation story

- **Dates (4 of 16 missed):** "these two winters", "Midsummer Eve" (twice), "tomorrow".
  Feast days and named seasonal days are not in the date grammar.
- **Promises (0/2):** the broken promise is phrased as "Oskar did not go to the lighthouse on
  Midsummer Eve", which needs the unparsed feast date. The fulfilled appointment ("tomorrow at
  noon" → "At noon the next day … met") needs relative-day matching across chapters.
- **Temporal check CT6:** "frost in June" inside an ice house is labelled "no warning". The library
  says UNCERTAIN (no place from the setting is named in that sentence, so the season cannot be
  checked). That is not a warning, but the evaluator counts it as a miss.
- **Revelation (0/1):** no identity proposal comes from the revealing passage "The pedlar set down
  his tray … He was Captain Abel Shore": the naming sentence's subject is a pronoun, and the
  TEXT_ASSERTED rule needs the description or name itself as the subject. The evaluator also finds
  no entity for the description "the pedlar".
- **Relationships (1/3):** "called her the Admiral" (an alias by naming verb with a pronoun
  object) and a kinship of the cook are missed.
- **Ambiguity CA2 (GENDER_CONFLICT):** the evaluator has no scorer for this kind and reports
  "unknown kind". The underlying error ("Mr. Lind" joined to Greta) is fixed.

## 4. Changes after the first run

All five are general rules, each with a new positive and negative control written after the first
run (`NameExtensionControlsTest`, `PostConfirmationControlsTest`). The dev scores, all 30 frozen pairs
and every earlier test are unchanged by them.

| Change | Rule | Controls |
|---|---|---|
| Family titles | An entity known only as family title + surname ("Mr. Lind") never absorbs a new given name ("Greta Lind"); a SHARED_NAME proposal with FAMILY_TITLE evidence goes to the author. Rank titles ("Captain") still extend. | Mr./Ada Brack stay apart; Captain Vey = Captain Oren Vey |
| Pronoun gender against a name extension | If the short form ("Rui") is referred to by one gender and the extended form ("Rui Okada") by the other, the cast is re-read with that extension blocked; the long form becomes its own character with cited PRONOUN_GENDER evidence, and later bare short forms abstain. An exact full-name match also outranks an extension. | she/he Lio splits; she/she Lio stays one |
| Initials | "A." and "I." are initials after a title or before another initial ("Prof. A. N. Okada"); otherwise they still end a sentence ("an A. Then"). | both directions |
| Travel places and fronted dates | Departure verbs take a "from" place ("sailed from Port Senna"), arrival verbs an "in" place ("arrived in Kell"), and a date opening the sentence ("On 10 June 1868, …") dates the clause it opens. The first-run miss CT1 (1 day where 4 are needed) is now a WARNING. | 1 day → WARNING; 8 days → CONSISTENT |
| Relative time with two anchors | When the date just before "a few days later" and the latest date so far differ, the span covers both and both are cited. | two anchors → UNCERTAIN; one anchor → CONSISTENT |

Also changed after the first run, with no effect on any score: paragraph lookup is indexed and the
timeline's year and anchor queries are precomputed (the 100k-word benchmark had spent minutes in
linear scans); `module-info.java` was added.

## 5. Independent qualification (release)

### Method

1. **Independent corpus.** For the release, three new invented stories were written by a separate
   author: a Claude (Opus 5.5) instance that received only
   [`fixtures/independent/AUTHORING-BRIEF.md`](../fixtures/independent/AUTHORING-BRIEF.md) and the
   format checker `scripts/check-labels.py`. It did not see the library's source code, its tests, the
   dev or confirmation stories, or any score. The brief requires all twelve challenge kinds of the
   release commission. Each story's `challenges` section names the passages that carry them.

   | Story | Words | Setting | Quotation marks |
   |---|---:|---|---|
   | `tidewell-log` | 1,709 | undersea station; two AIs (Oriel, Wick); a cephalopod, Lantern | straight `"` |
   | `bread-before-kings` | 1,679 | 1871 uprising; two Teodor Haskas; a parrot called the Magistrate | curly `“ ”`, nested `‘ ’` |
   | `heron-at-saltmarrow` | 1,657 | two Tams; a heron spirit, Imbrel; an AI, the Warden | British `‘ ’` |

   Labels: 326 mentions, 167 quotations, 75 events, 80 dates, 18 deliberately ambiguous cases,
   24 unscored expectations, plus 29 segmentation cases (`fixtures/segmentation/independent.json`).
2. **Frozen before evaluation.** Commit `576ce08` added the corpus and
   `fixtures/independent/HASHES.txt` (sha256 of the brief, the nine story files and the
   segmentation cases) before any run. Check: `shasum -a 256 -c fixtures/independent/HASHES.txt`.
3. **Blind run on the unchanged release candidate.** The RC jar (sha256 `6459170c…d823`) was scored
   once by `scripts/IndependentQualification.java`, which uses the library's public classes,
   including the evaluation package. The jar was built at the local commit `ae94c9f`. Before
   publication, that commit's history was rewritten to remove machine-specific paths, and
   `8fde8e3` replaced it. `literarynlp-core` and the parent POM are identical in the two. The output is kept byte for byte as `reports/qualification/independent-blind-rc.json`
   (sha256 `206439dc…b6ec`, commit `bb53de2`). It is never regenerated.
4. **Post-fix run.** Six general rules followed (below, in five rows). Each has new controls, written after the
   blind run in different words, that fail on the RC jar and pass now. The same script on the
   release build wrote `independent-post-fix.json`. `independent-reference.json` is the same
   evaluation with the Python BookNLP comparison.
5. **Not changed:** no fixture, label or hash. The dev and confirmation reports
   (`dev.json`, `confirmation-post-fix.json`) regenerate byte-identically, apart from the `java`
   field, after every one of the fixes.

**Limits of the independence.** The author is a model from the same family as the developer, not a
human annotator, and the brief, while it contains no code, does describe the label formats and
the challenge kinds. The scores below come from one author and about 5,000 words. Read them as a
stress test of known-hard phenomena, not as a population estimate.

### Results: blind RC run against post-fix

Segmentation, 29 cases and 58 gold boundaries: blind **27/29** (60 boundaries emitted; "Mk. IV"
and "No. 7" were split). Post-fix **29/29** (58 emitted). The regex baseline gets 14/29.
| Cast and dialogue | Tidewell blind / post | Bread blind / post | Heron blind / post | Total, blind | Total, post-fix |
|---|---:|---:|---:|---:|---:|
| Gold mentions | 127 / 127 | 123 / 123 | 76 / 76 | 326 | 326 |
| Found (span match) | 111 / 112 | 97 / 97 | 60 / 60 | 268 | 269 |
| Linked | 106 / 106 | 96 / 96 | 55 / 55 | 257 | 257 |
| **Linked to the wrong character** | 11 / 11 | 5 / 5 | 6 / 6 | 22 | 22 |
| Left ambiguous | 5 / 6 | 1 / 1 | 5 / 5 | 11 | 12 |
| Same-person pairs correct / emitted | 647/823 / 647/823 | 245/263 / 245/263 | 199/273 / 199/273 | 1091/1359 | 1091/1359 |
| Gold same-person pairs | 1065 / 1065 | 997 / 997 | 425 / 425 | 2487 | 2487 |
| Gold quotations | 71 / 71 | 50 / 50 | 46 / 46 | 167 | 167 |
| Speaker correct | 35 / 37 | 34 / 34 | 13 / 14 | 82 | 85 |
| **Speaker wrong** | 3 / 1 | 2 / 0 | 5 / 5 | 10 | 6 |
| Abstained | 32 / 32 | 13 / 15 | 24 / 23 | 69 | 70 |
| Text gives no speaker: abstained / attributed | 1/0 / 1/0 | 1/0 / 1/0 | 3/1 / 4/0 | 5/1 | 6/0 |
| Nearest-name baseline correct / wrong | 42/28 / 42/28 | 24/25 / 24/25 | 22/20 / 22/20 | 88/73 | 88/73 |
| BookNLP-faithful mode: wrong links | 14 / 14 | 7 / 7 | 13 / 13 | 34 | 34 |
| BookNLP-faithful mode: speaker correct / wrong | 36/11 / 38/9 | 36/3 / 34/6 | 21/5 / 22/5 | 93/19 | 94/20 |
| Addressees TP / FP / FN | 13/0/51 / 13/0/51 | 12/2/34 / 12/2/34 | 0/0/37 / 0/0/37 | 25/2/122 | 25/2/122 |

| Events, dates, editorial | Tidewell blind / post | Bread blind / post | Heron blind / post | Total, blind | Total, post-fix |
|---|---:|---:|---:|---:|---:|
| Event triggers found (25 labelled per story) | 8 / 8 | 6 / 6 | 11 / 11 | 25 | 25 |
| Polarity correct / labelled | 8/8 / 8/8 | 6/6 / 6/6 | 11/11 / 11/11 | 25/25 | 25/25 |
| Modality correct / labelled | 7/8 / 7/8 | 5/6 / 5/6 | 9/11 / 9/11 | 21/25 | 21/25 |
| Stance correct / labelled | 6/8 / 6/8 | 5/6 / 5/6 | 7/11 / 7/11 | 18/25 | 18/25 |
| Subject correct / wrong / abstained | 2/1/5 / 2/1/5 | 0/1/2 / 0/1/2 | 2/1/7 / 2/1/7 | 4/3/14 | 4/3/14 |
| Source correct / wrong | 5/3 / 5/3 | 5/1 / 5/1 | 2/9 / 2/9 | 12/13 | 12/13 |
| Dates found / labelled | 11/25 / 11/25 | 13/30 / 13/30 | 11/25 / 11/25 | 35/80 | 35/80 |
| Date kind correct | 11 / 11 | 13 / 13 | 11 / 11 | 35 | 35 |
| Temporal checks passed / labelled | 0/2 / 0/2 | 1/6 / 1/6 | 0/5 / 0/5 | 1/13 | 1/13 |
| Promise outcomes found / labelled | 0/2 / 0/2 | 0/2 / 0/2 | 0/1 / 0/1 | 0/5 | 0/5 |
| Spelling: expected found / expected | 1/1 / 1/1 | 0/0 / 0/0 | 0/1 / 0/1 | 1/2 | 1/2 |
| Spelling: must-not-flag violations / pairs | 0/1 / 0/1 | 1/5 / 1/5 | 0/4 / 0/4 | 1/10 | 1/10 |
| Relationships found / labelled | 0/5 / 0/5 | 2/10 / 2/10 | 0/11 / 0/11 | 2/26 | 2/26 |
| Revelations recognised | 0/3 / 0/3 | 0/6 / 0/6 | 0/4 / 0/4 | 0/13 | 0/13 |
| Ambiguities (strict scorer) | 0/5 / 0/5 | 0/5 / 0/5 | 0/8 / 1/8 | 0/18 | 1/18 |

| Properties and correction | Tidewell blind / post | Bread blind / post | Heron blind / post | Total, blind | Total, post-fix |
|---|---:|---:|---:|---:|---:|
| Citations valid / checked | 992/992 / 989/989 | 1026/1026 / 1012/1012 | 838/838 / 837/837 | 2856/2856 | 2838/2838 |
| Journal paragraph references beyond the chapter / checked | 0/1866 / 0/1829 | 0/1748 / 0/1689 | 0/1135 / 0/1128 | 0/4749 | 0/4646 |
| Identity proposals (approved without author) | 3/0 / 3/0 | 12/0 / 12/0 | 0/0 / 0/0 | 15/0 | 15/0 |
| Entities merged in the analysis | 0 / 0 | 0 / 0 | 0 / 0 | 0 | 0 |
| Author answers recorded | 12 / 13 | 13 / 13 | 15 / 16 | 40 | 42 |
| Replayed ACTIVE or INTENTIONAL | 12 / 13 | 13 / 13 | 15 / 16 | 40 | 42 |
| Mention + speaker answers reflected in retrospective / given | 12/12 / 13/13 | 2/2 / 2/2 | 13/13 / 13/13 | 27/27 | 28/28 |
| AUTHOR reinterpretations after answers | 12 / 13 | 5 / 5 | 13 / 13 | 30 | 31 |
| Journals byte-identical after answers (1 = yes) | 1 / 1 | 1 / 1 | 1 / 1 | 3 | 3 |
| Edited cited paragraph → STALE (1 = yes) | 1 / 1 | 1 / 1 | 1 / 1 | 3 | 3 |
| Decisions not citing the edit that changed | 0 / 0 | 0 / 0 | 0 / 0 | 0 | 0 |
| Revoke → REVOKED (1 = yes) | 1 / 1 | 1 / 1 | 1 / 1 | 3 | 3 |

The scorer's SAME_NAME test asks for exactly as many characters in the retrospective view as the
gold has. It therefore also fails when one character is split into fragments (Bread A1, A2), as
well as when two are joined. Read mention by mention instead, the outcomes are:

- **Kept apart:** the parrot and Magistrate Holl. After the fix, also Tamsin Rook and Old Tam Gully
  in the retrospective view.
- **Joined:** the AI Oriel and Dr. Oriel Vance, and the two Teodor Haskas.

### Deliberately ambiguous passages: assertion against abstention

The strict scorer passes a SPEAKER or IDENTITY case only if the system abstains *and* lists every
labelled candidate. Abstention alone counts as a fail. The table therefore also counts where a
deliberately open passage received a firm answer.

| 18 cases | Blind RC | Post-fix |
|---|---:|---:|
| SPEAKER (8): abstained | 7 | **8** |
| SPEAKER: given a speaker anyway | 1 (Heron A7, "Halfway") | **0** |
| IDENTITY (8): abstained (AMBIGUOUS) | 1 | 1 |
| IDENTITY: no mention extracted, so no assertion | 5 | 5 |
| IDENTITY: linked firmly | 2 | 2 |
| SAME_NAME (4): kept apart | 1 | 2 |
| SAME_NAME: joined | 3 | 2 |

The two firm IDENTITY links:
- Tidewell A2: "Oriel" in Wick's line goes to the AI. The text never says which Oriel.
- Heron A8: "The woman" at the ferry goes to "that woman", the earlier description of the Warden.

### Python BookNLP on the independent stories

The stories were run offline and twice each through `reference/python-booknlp/run.sh`. Run 1 and
run 2 gave byte-identical outputs. Every BookNLP token offset matches the exported text
(`runs/indep-*.offset-check.json`); logs and outputs are in `reference/python-booknlp/runs/`.

| Python BookNLP 1.0.7 small | Tidewell | Bread | Heron | Total |
|---|---:|---:|---:|---:|
| Tokens verified / tokens | 2176/2176 | 2065/2065 | 2057/2057 | 6298/6298 |
| Mentions found (span match) | 113 | 104 | 68 | 285 |
| **Linked to the wrong character** | 13 | 6 | 13 | 32 |
| Same-person pairs correct / emitted | 579/716 | 256/278 | 240/390 | 1075/1384 |
| Quotations matched | 68 | 46 | 40 | 154 |
| Speaker correct | 40 | 39 | 19 | 98 |
| **Speaker wrong** | 27 | 6 | 19 | 52 |
| Text gives no speaker: attributed anyway | 1 | 1 | 2 | 4 |

Over the 167 gold quotations, LiteraryNLP (post-fix) gives 85 right and 6 wrong, and abstains on 70.
Over the 154 quotations it matched, BookNLP gives 98 right and 52 wrong, and never abstains. In wrong links, LiteraryNLP has 22 of 257
linked mentions and BookNLP 32 of 285. LiteraryNLP's same-person pairs are 1,091 correct of 1,359
emitted (80.3%), against BookNLP's 1,075 of 1,384 (77.7%). Both recover about 43–44% of the gold pairs.

### Changes after the blind run

The controls are in `IndependentFollowUpControlsTest`, 14 tests in all. Every positive control below
fails on the RC jar.

| Change | Rule | Controls |
|---|---|---|
| Speech-tag subject | In "X, who …, and Y said, "…"", the name or description directly before the verb is its subject. A pronoun there is not skipped in favour of an earlier name. | Mirren speaks; "Pell, turning to Mirren, said" stays Pell; "when Mirren had finished he said" is not Mirren |
| Capitalised first words | A sentence-initial word not seen mid-sentence elsewhere is not a name when a preposition or subject pronoun follows ("Halfway over she", "Salt before supper", "Entered by"). A number word is never a name ("Nineteen days", "Twenty-two boats"), and neither is a word followed directly by a determiner ("Play the authorization"). Adverbs such as "Afterwards" are no longer read as part of a name. | the false names disappear; "Corran across the deck" (Corran seen mid-sentence) and "Seven the clerk" stay names |
| Number abbreviations | "No.", "Mk.", "Vol.", "Fig.", "Op." and "pp." keep their full stop before a numeral ("No." before digits only). | "Mk. II", "No. 12", "Vol. 3" stay whole; "said No. I asked" and "any vol. Then" still split |
| Pronoun recency | A pronoun that is already resolved keeps its character in the scene. A courier known only as "him" stays a candidate for a later "He". | "He" is AMBIGUOUS between Toller and the courier; with no courier it still links to Toller |
| Shared setting alias | An alias the setting gives to two canonical names ("Tam" for Tam Gully and for Tamsin Rook) asserts no identity. The blind run's retrospective merged the two Tams through it. | two Wrens stay apart; a single alias still applies next to the shared one |

Effect on the independent corpus:
- wrong speakers fall from 10 to 6
- a line the text leaves without a speaker is no longer given one
- segmentation goes from 27/29 to 29/29
- one SAME_NAME case now passes

Two side effects run the other way:
- **Citations checked:** fewer citations are checked, 2,838 against 2,856, because the false names and attributions that were removed no longer carry citations. All of them are still valid.
- **BookNLP-faithful comparison mode, Bread:** speakers go from 36 right and 3 wrong to 34 right and 6 wrong. The mode always takes the most recent candidate, and resolved pronouns now count towards recency. Across the three stories it goes from 93/19 to 94/20.

### Unscored expectations (manual review of the post-fix build)

The 24 statements in `unscoredExpectations` were checked by hand against `analyze`, `first-reading`,
`retrospective` and `check` output. **9 hold, 8 hold in part, 7 fail.** This review was done on the
post-fix build only.

| | Holds | In part | Fails |
|---|---|---|---|
| Tidewell | U1 clock times are not years; U3 suit and voice never merged; U4 no year asserted for "nine years ago, or ten"; U6 no query on "Three weeks" against "Nineteen days" | U2 chapters 1–3 never name Sefa or Oriel as culprit, but the retrospective corrects nothing without author answers; U7 narrator "I" left unresolved, not named Halla | U5 "Which Oriel?" linked to Oriel Vance, and "Oriel Wick" read as one name; U8 COLD, MOUTH SHUT, WARM and LIGHT-CARRIER become named characters (not speech, though) |
| Bread | U4 NFD and NFC "Aurélie" are one name, with no query; U8 no event names the informer | U2 the first reading never names Dask, but there is no automatic retrospective link; U3 "Father Brask" becomes a character, though linked to no one; U5 the revolutionary dates are not converted and "Seedmonth" is not queried, but they are not recognised as dates and "Year II" and "Seedmonth" become names; U7 no false merge and Kestrel is grouped via the setting, but "Aurélie Doss" and "Lina Haska" are not proposed | U1 both Teodor Haskas are one entity; U6 Holl's recorded words are SPOKEN with three possible hearers |
| Heron | U3 "old times’ sake" is one quotation; U5 no age query; U8 the boat is not identified with Imbrel | U1 chapters 2–3 never name Imbrel, but there is no automatic reassignment; U2 "The Gullys" is not a character, but "two Tams" is | U4 "that woman from the council" becomes a nominal character; U6 the two "my mother"s are one; U7 "She" in c4.p10 goes to Gran |

### Gold review

Each wrong link and wrong speaker in the post-fix run was read against the text. No gold error was
found, so there is no errata file and the frozen labels stand as written. One setting entry, "Tam"
given to two people, is legitimate author data. It exposed the shared-alias bug fixed above.

### Remaining limitations (independent run)

- **Identical and shared names are joined.** Two people with the same full name are one entity, and
  so are an AI named after a dead person and that person. A short form that matches one of two
  people ("Tam") links to the exact match. The library proposes nothing here, so the author must
  correct it.
- **Revelations are not recognised (0/13).** Disguise and impersonation are kept apart in the first
  reading, but the retrospective changes only through the setting or author answers. With the
  answers, every mention and speaker correction is reflected (28/28) and the first-reading journals
  stay byte-identical.
- **Vague and in-world dates.** 35 of 80 labelled dates are found: "that winter", "yesterday",
  "the first thaw" and revolutionary-calendar dates are missed. Of 13 labelled temporal checks,
  only 1 passes, and no promise outcome is found (0/5).
- **Relationships (2/26) and addressees (25 found, 122 missed)** are sparse.
- **Event attributes:** source is wrong 13 times out of 25, mostly speech reported inside
  quotations, and the subject is found 4 times out of 21.
- **Capitalised non-names:** all-caps glosses and signs (COLD, SEAL FAULT), imperatives followed by
  a comma or a name ("Think, Teo", "Ask Tam") and in-world terms (Seedmonth, Year II) still become
  characters.
- **Nonhuman speakers:** AIs and animals are handled as ordinary named characters. The library has no
  notion of "nonhuman" and draws no inference from it.

## 6. Re-running

```
mvn -o -pl literarynlp-core -am install
java -jar literarynlp-core/target/literarynlp-0.1.0.jar eval fixtures --stories dev --reference reference --out dev.json
java -jar literarynlp-core/target/literarynlp-0.1.0.jar eval fixtures --stories confirmation --reference reference --out conf.json
```

`--reference reference` adds the Python BookNLP comparison (see [COMPARISON.md](COMPARISON.md)).

The independent qualification (section 5):

```
java -cp literarynlp-core/target/literarynlp-0.1.0.jar scripts/IndependentQualification.java fixtures independent.json
java -jar literarynlp-core/target/literarynlp-0.1.0.jar eval fixtures --stories independent --reference reference --out independent-reference.json
```
