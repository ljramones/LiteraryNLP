# Authoring brief: independent confirmation corpus

This brief is the only guidance the author of `fixtures/independent/` received. It is kept with the
fixtures so a reader can see exactly what the author was and was not told.

## Purpose

LiteraryNLP reads English fiction and offers a novelist cited, inspectable evidence: who appears,
which names may be the same person, who spoke each line, which dates or spellings merit a question,
and what a first reading suggested before a later revelation changed it. Its principles:

- A reliable "unresolved" is better than a plausible wrong answer. When the text does not establish
  something (a speaker, an identity), the right output is an abstention with the candidates.
- Every finding must lead back to the exact passage.
- The tool never decides identity: two names are only ever proposed as the same person; the author
  confirms or rejects.
- The first-reading journal for chapter k may use only chapters 1..k, never later chapters or the
  author's story bible.
- Creative authority stays with the author.

This corpus measures the release candidate on material its developers have never seen. Write it as a
careful human annotator would: label the truth of the story and what the text establishes, not what
you guess a program can do. Do not make passages artificially impossible, and do not make them easy.

## Independence rules

- Do not read any LiteraryNLP source code (`literarynlp-*/`), the other fixtures (`fixtures/dev`,
  `fixtures/confirmation`, `fixtures/pairs`, `fixtures/segmentation/dev.json`,
  `fixtures/segmentation/confirmation.json`), `reports/`, `docs/`, `examples/` or `reference/`, and
  do not read the peer repositories next to LiteraryNLP. Do not run the library.
- You may read this brief and `scripts/check-labels.py` (an anchor checker with no LiteraryNLP code).
- Use entirely invented material: no real people, organisations, brands, songs or existing works,
  and no imitation of a known novel's characters or plot. No network access.
- Write only inside `fixtures/independent/` and the file `fixtures/segmentation/independent.json`.

## Deliverables

Three short stories, each 1,500 to 2,500 words in 4 to 6 chapters, in different settings and
registers. Each story `<stem>` has three files in `fixtures/independent/`:

- `<stem>.book.json`: the text.
- `<stem>.labels.json`: the expected results, written with the story.
- `<stem>.setting.json`: the author's story bible (author knowledge, not text).

Use one consistent quotation style per story, and between them cover: straight double quotes
(`"…"`), curly double quotes (`“…”`) and British curly single quotes (`‘…’`, with `“…”` for quotes
inside quotes).

Also `fixtures/segmentation/independent.json`: 20 to 30 sentence-splitting cases.

Between them the stories must include each of these, more than once where natural:

1. Identical names belonging to different individuals.
2. Birth names, adopted names and revolutionary or underground aliases.
3. Disguises and impersonation.
4. Nonhuman intelligent characters (animals, spirits or other beings that think and speak).
5. Artificial intelligences as speakers and as individuals.
6. Unreliable testimony and mistaken identity.
7. Flashbacks and recollections.
8. Relative dates and uncertain chronology.
9. Interrupted dialogue ("I think," she said, "we should go.") and nested dialogue (a character
   quoting another character).
10. Relationships that change over time.
11. Apparent contradictions that a later revelation explains.
12. Deliberately ambiguous passages, where the text truly does not settle who spoke or who is meant.

## File formats

### book.json

```json
{"schema": "literarynlp.book.v1", "documentId": "indep-<stem>", "title": "…",
 "note": "Invented independent confirmation story. Frozen with its labels before evaluation.",
 "chapters": [{"id": "c1", "title": "…", "paragraphs": [{"id": "c1.p1", "text": "…"}]}]}
```

Paragraph ids are `c<chapter>.p<paragraph>`. Text is UTF-8; use NFC unless a non-NFC form is a
deliberate test (then say so in the labels' `conventions`).

### setting.json

```json
{"schema": "literarynlp.setting.v1", "documentId": "indep-<stem>",
 "note": "Author-supplied story bible. Author knowledge: editorial checks may use it, first-reading journals must not.",
 "calendar": "GREGORIAN",
 "places": [{"name": "…", "hemisphere": "NORTH", "climate": "TEMPERATE", "features": []}],
 "travel": [{"from": "…", "to": "…", "minimumDays": 3, "mode": "road", "bidirectional": true}],
 "approvedSpellings": ["…"],
 "approvedAliases": [{"alias": "…", "canonical": "…"}],
 "approvedVariants": [["…", "…"]]}
```

`hemisphere` is NORTH or SOUTH; `climate` is a word such as TEMPERATE, ALPINE, TROPICAL, ARID or
POLAR; `features` may include PERENNIAL_SNOW_ON_SUMMIT. Travel routes give the minimum days a
journey can take. A story set off-world or in an invented calendar may still use GREGORIAN dates.

### labels.json

```json
{"schema": "literarynlp.labels.v1", "documentId": "indep-<stem>",
 "annotator": "…who wrote it and when, before any evaluation…",
 "conventions": {"…": "…"},
 "entities": [], "revelations": [], "mentions": [], "nonPersonNames": [], "quotes": [],
 "events": [], "relationships": [], "temporal": [], "dates": [], "promises": [],
 "spelling": {"expectedCandidates": [], "mustNotFlag": []},
 "ambiguities": [], "challenges": [], "unscoredExpectations": []}
```

**Anchors.** Most items point at text with `{"p": "<paragraph id>", "text": "<exact text>", "occ": n}`:
the n-th occurrence (1-based) of that exact text inside that paragraph, each search starting one
character after the previous match. Copy the text exactly, including curly apostrophes.

**entities**: every character, `{"id": "UPPER_SNAKE", "name": "…", "kind": "PERSON", "gender": "F|M|X|N|UNKNOWN", "nature": "HUMAN|AI|NONHUMAN", "aliases": [], "note": "…"}`.
Every individual who can act or speak is `"kind": "PERSON"`, whatever its nature. `X` is a nonbinary
or they/them character, `N` one referred to as "it". Add `"role"` where useful.

**mentions**: `{"p", "text", "occ", "entity", "type": "PROPER|TITLE|NOMINAL", "inQuote": true?}`.
`entity` is the author's truth: the individual meant. PROPER spans cover a title or honorific plus
the capitalised name tokens ("Dr. Vell", "Captain Ines Roa", "Unit Seven"), without a possessive
"'s" or lowercase adjectives. TITLE is a title or kinship word used as a name ("Mother", "the
Colonel"). NOMINAL spans include their determiner or possessive pronoun ("the stranger", "her
brother"). Pronouns are not labelled. Label every PROPER and TITLE mention of a character, in
narration and in dialogue, and every NOMINAL mention that stands for a particular character where
it matters (first uses, disguises, descriptions later revealed). State in `conventions` how you
label a name used by mistake (for example a character greeting a stranger by someone else's name).

**nonPersonNames**: capitalised names that are not characters: `{"p", "text", "occ", "kind": "PLACE|ORGANIZATION|VESSEL|OBJECT|OTHER"}`.

**quotes**: every quotation: `{"p", "text", "occ", "speaker": "<entity>|null", "candidates": [], "addressees": [], "notHearers": [], "possibleHearers": [], "nested": true?, "reportedBy": "<entity>"?, "note": "…"}`.
`text` is the text between the outer quotation marks. An interrupted line is two quotes with the
same speaker. A nested quote (a character quoting someone) is labelled separately with
`"nested": true`, `speaker` the original speaker if the text establishes one, and `reportedBy` the
character repeating it. `speaker: null` means the text does not establish who spoke; then
`candidates` must list the plausible speakers, and an abstention is the correct output.
`notHearers` are characters the text establishes did not hear the line; `possibleHearers` those it
leaves open.

**events**: 15 to 25 per story, chosen for difficulty (negation, hypotheticals, hearsay,
recollection, claims later contradicted): `{"id": "E1", "p", "trigger": "<exact verb text>", "occ"?, "subject": "<entity>"?, "predicate": "<lemma>", "object": "…", "polarity": "POSITIVE|NEGATIVE", "modality": "ACTUAL|SPECULATIVE|HYPOTHETICAL|FUTURE", "stance": "NARRATED|WITNESSED|HEARSAY|REPORTED|RECOLLECTION|ASSERTED_BY_CHARACTER", "source": "NARRATOR|UNKNOWN|<entity>", "time": "<exact date text>"?, "note": "…"}`.
`source` is who the text attributes the claim to. Give `time` only when a date expression in the
same sentence dates the event.

**relationships**: `{"id": "R1", "a": "<entity>", "relation": "SPOUSE|SIBLING|PARENT_OF|CHILD_OF|GRANDPARENT_OF|AUNT_UNCLE_OF|COUSIN|FRIEND|ALIAS|RELATED", "b": "<entity>", "evidence": [anchor…], "validFrom": "<paragraph>"?, "endedAt": "<paragraph>"?, "note": "…"}`.
For ALIAS, `b` is the alias text itself. Use `validFrom` and `endedAt` for relationships that change.

**temporal**: editorial checks a careful copy editor holding the setting file would make:
- `{"id": "T1", "kind": "TRAVEL", "entity", "from", "to", "evidence": ["<paragraphs>"], "expected": "WARNING|NO_WARNING|UNCERTAIN", "reason"}`:
  the last evidence paragraph is the arrival. WARNING when the dates prove the journey was faster
  than the setting allows, NO_WARNING when they show it was possible, UNCERTAIN when the text's
  relative or vague times leave it open.
- `{"kind": "AGE", "entity", "evidence", "expected", "reason"}`: a stated age against a stated
  birth year and the story's dates.
- `{"kind": "SEASON", "evidence", "expected", "reason"}`: weather or season against the date,
  hemisphere and climate.
- `{"kind": "ERA_DATE", "evidence", "text": "<exact era date>", "expected": "PRESERVED_AS_WRITTEN"}`:
  a date in a non-Gregorian era that must be kept as written, not converted.

**dates**: every time expression: `{"p", "text", "kind": "ABSOLUTE|ABSOLUTE_NO_YEAR|MONTH|YEAR|RELATIVE|DURATION|ERA"}`.
`text` is the phrase that expresses the time, including its determiner or quantifier ("A few days
later", "the next morning", "three weeks", "that winter") but not a leading preposition ("on",
"in", "by", "at"). ABSOLUTE has day, month and year; ABSOLUTE_NO_YEAR day and month; MONTH a month
(with or without year); YEAR a year alone; RELATIVE a time stated relative to another; DURATION a
length of time; ERA a date in a named non-Gregorian era. A kind outside this list is allowed and
will simply be counted as a miss.

**promises**: `{"id": "P1", "p", "quote": "<exact quoted text>", "promiser", "promisee", "expected": "FULFILLED|BROKEN|OUTSTANDING", "fulfilledAt"?: "<paragraph>", "brokenAt"?: "<paragraph>"}`.

**spelling**: `expectedCandidates` lists name spellings that look like an inconsistency a copy editor
should query (`{"forms": ["Ansel", "Ancel"], "evidence": ["<paragraphs>"]}`); `mustNotFlag` lists
pairs that must not be queried (`{"forms": ["…", "…"], "reason": "…"}`: identical names of different
people, canonically equivalent Unicode forms, deliberate variants the setting approves).

**ambiguities**: deliberate hard cases, each `{"id": "A1", "kind": …}`:
- `SPEAKER`: `{"p", "text": "<quote text, unique in its paragraph>", "candidates": [entities]}`: the
  text does not settle who spoke.
- `IDENTITY`: `{"p", "text": "<mention text, first occurrence in its paragraph>", "candidates": [entities], "gold": "<entity>"?}`:
  the text does not settle who is meant (give `gold` if the author knows). With `"candidates": []`
  it is a description that the text never ties to any named character, and must stay unnamed.
- `SAME_NAME`: `{"forms": ["…"], "entities": [entities]}`: different individuals sharing a name,
  who must stay distinct.
Other kinds are allowed but will be scored as misses.

**revelations**: `{"entity", "surface": "<the earlier description exactly as written, e.g. the stranger>", "revealedAt": "<paragraph>", "anchor": {"p", "text", "occ"}}`:
a passage where the text itself establishes that a figure described or named one way is a named
character. `anchor` is the revealing words.

**challenges**: an index tying each of the twelve required cases to the items that test it:
`{"case": 1, "name": "identical names", "items": ["A2", "mentions c2.p3 'Tomas'", "T3"], "note": "…"}`.

**unscoredExpectations**: anything a careful reader would expect that the formats above cannot
express, written as a precise, checkable statement: `{"id": "U1", "statement": "…", "evidence": [anchors or paragraphs]}`.

### segmentation/independent.json

```json
{"schema": "literarynlp.segmentation-labels.v1", "set": "independent", "note": "…",
 "cases": [{"id": "I1", "text": "…", "sentences": ["…", "…"]}]}
```

Each case is a short passage and its expected sentences, exactly as substrings in order (whitespace
between sentences is dropped). Include abbreviations, initials, dialogue tags after question and
exclamation marks, interrupted and nested quotes, ellipses, dashes, decimals, times and unit or
model designations.

## Checking

Run `python3 -I scripts/check-labels.py fixtures/independent/<stem>.book.json` for each story and
fix every reported problem (notes are informational). Re-read each story against its labels once
more for truth: the labels are the answer key.

When done, reply with the three stems, word counts, label counts per section, and a short list of
the hardest items. Do not run any part of LiteraryNLP and do not commit.
