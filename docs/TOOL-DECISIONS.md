# Tool decisions

Which third-party tools LiteraryNLP adopts, keeps as comparators, or rejects, and the evidence for each.
Every decision has a test in the comparison harness `literarynlp-eval` (Maven profile `eval`, never
distributed). The tests score each tool on the labelled fixtures with the same core scorers the library
uses, and fail if the evidence a decision rests on changes. The core library (`literarynlp-core`) has no
third-party dependency, and none of the decisions below adds one.

Measured 2026-12-22 on an Apple M4 Max (arm64), macOS, JDK 25.0.4, Maven 3.10.3. Timings come from one
JVM (or one CPython process for spaCy): best of several warm runs. They vary by 10–30 % between runs,
so read them as orders of magnitude.

## Reproduce

```bash
# once, opt-in download of the two OpenNLP models (about 0.36 MB) into .work/opennlp-models
LITNLP_ALLOW_DOWNLOADS=1 scripts/setup-opennlp-models.sh

# only if the fixtures change: re-record the spaCy outputs, offline, with the existing Python BookNLP venv
scripts/eval-spacy/run.sh

# the comparison tests (core 0.1.0 already installed in .work/m2; never built with -am)
mvn -q -Dmaven.repo.local=$PWD/.work/m2 -Dmaven.repo.local.tail=$HOME/.m2/repository -Peval -pl literarynlp-eval test
```

After the setup script the tests run offline (`mvn -o` works). Without the models, the two OpenNLP tests
are skipped. Each test writes its raw counts to `literarynlp-eval/target/eval-reports/<name>.json`.

## Summary

| Tool | Version | Licence | Decision | Test class | Key numbers |
|---|---|---|---|---|---|
| Apache OpenNLP (sentence detector, tokenizer) | opennlp-tools 2.5.14; models `opennlp-models-{sentdetect,tokenizer}-en` 1.3.0 (ud-models-1.3, trained with OpenNLP 2.5.4 on UD 2.16) | Apache-2.0 (code and models); training data UD English EWT CC BY-SA 4.0 | **Optional comparator** (eval harness only), not adopted | `OpenNlpComparisonTest` | Whole cases right: dev 17/25 (core 25/25, baseline 16/25); confirmation 13/23 (core 22/23, baseline 15/23). Token cases 1/3 and 0/3 (core 3/3 and 3/3). Story paragraphs split as the core does: 59/65. 1.24 ms against the core's 0.14 ms per pass over 65 paragraphs |
| spaCy | spaCy 3.7.5 + en_core_web_sm 3.7.1 (CPython 3.10.22) | MIT (library and model) | **Optional comparator** through recorded outputs; not a dependency | `SpacyComparisonTest` | Parser: dev 22/25, confirmation 20/23. Senter: 21/25, 18/23. Token cases 1/3 in each set. Story paragraphs identical to the core: parser 61/65, senter 64/65. 130 ms (parser) / 107 ms (senter) per pass in CPython |
| LanguageTool (English spell checker) | language-en 6.8 | LGPL-2.1-or-later | **Reject for names**; general prose: not bundled (authors can run it themselves) | `LanguageToolComparisonTest` | en-GB flags on invented names: dev 13/13, confirmation 13/18. Near-spelling pairs caught 1/2 (core 2/2). Flags on decomposed (NFD) names: 2 (core 0). Valid British "pedlar" flagged 4×. Cost: 87 jars, 61.8 MB, 1.2 s start-up |
| Apache Lucene | lucene-core + lucene-analysis-common 10.6.1 | Apache-2.0 | **Reject for in-scope lookup** (QuoteLocator stays); **defer** for ranked search over many books | `LuceneComparisonTest` | Repeated wording: locator Ambiguous (2 candidates), Lucene ranks 2 hits. Altered punctuation: locator NotFound, Lucene 2 hits. 500 books: index 218 ms / 1.6 MB, query 0.79 ms against the locator's 11.25 ms (exact) and 21.68 ms (folded). 6.6 MB of jars |
| JGraphT | jgrapht-core 1.5.3 | EPL-2.0 or LGPL-2.1-or-later | **Reject** (core BFS kept); JGraphT stays as a test oracle | `JGraphTComparisonTest` | Ordered pairs with the same reachability and hop count: dev 16/16, confirmation 16/16, seeded synthetic graph 5000/5000 (4878 reachable), with identities folded 5000/5000 |
| HeidelTime / Choco | not fetched | HeidelTime GPL-3.0 + TreeTagger (own licence), Choco BSD-4-Clause: **not verified locally** | **Reject**; keep simple date arithmetic | `DateArithmeticCoverageTest` | Core arithmetic covers 7/7 dev qualification checks: explicit date, inferred year, birth year excluded, exact intervals (WARNING, CONSISTENT), vague span → UNCERTAIN, era date kept, age |
| Stanford CoreNLP | 4.6.0 (local clone at v4.6.0 plus one commit) | GPL (LICENSE.txt is the GPL-3 text; README says "v2 or later"; Maven Central POM says GPL-3) | **Reference only**; not distributable with the Apache-2.0 core; no comparison run | `CoreNlpReferenceTest` | 0 model files in the clone. Models jar 474,409,584 bytes; English models 444,735,270 bytes (sizes from HTTP HEAD; not downloaded) |
| RDF stores, vector databases, agent frameworks | — | — | **Deferred** | — | See the end of this document |

## 1. Apache OpenNLP: optional comparator

`OpenNlpComparisonTest` runs `SentenceDetectorME` and `TokenizerME` (UD English EWT models 1.3) through
`SegmentationScorer.score(cases, fn)`, next to the core segmenter and the regular-expression baseline.

| Set | Segmenter | Cases with every sentence right | Gold boundaries found (system boundaries) | Token cases right |
|---|---|---|---|---|
| dev | core | 25/25 | 45/45 (45) | 3/3 |
| dev | baseline | 16/25 | 43/45 (53) | 0/3 |
| dev | OpenNLP | 17/25 | 41/45 (45) | 1/3 |
| confirmation | core | 22/23 | 42/42 (43) | 3/3 |
| confirmation | baseline | 15/23 | 40/42 (49) | 0/3 |
| confirmation | OpenNLP | 13/23 | 36/42 (43) | 0/3 |

OpenNLP's misses are the ones that matter in fiction. It splits after abbreviations and initials
("Mrs." / "Hale", "Capt.", "Prof.", "Mt.", "Dr. J. R." / "Abernathy", "3 p.m." / "on Tuesday"). It
joins consecutive quoted utterances ("“Stop!” “Why?”"). It splits after an ellipsis inside a sentence
and does not split Japanese at 。. It keeps "Mara’s", "boys’" and "fire’s" whole, and once splits "It’s"
into "I" + "t’s". On confirmation it scores below the regex baseline (13 against 15). The core's one
confirmation miss is C7 ("Prof. A." / "N. Okada").

Over every non-empty story paragraph (35 dev + 30 confirmation), OpenNLP finds all of the core's
internal sentence boundaries (28/28 and 20/20) and adds 6 of its own: 4 + 2, after "Mr."/"Mrs." (3) and
between a question in quotes and its dialogue tag (3). That leaves 31/35 and 28/30 paragraphs split
identically. Speed over the same 65 paragraphs (6,186 UTF-16 code units): 1.24 ms for OpenNLP sentences
plus tokens, against 0.14 ms for the core's tokens, quotations and sentences together. Loading the
models takes 34 ms. Cost if adopted: opennlp-tools 1.4 MB plus slf4j-api, and 0.35 MB of models whose
training data is CC BY-SA 4.0. The tool stays as a comparator in the harness because it is cheap and
independent of the core's rules.

## 2. spaCy: optional comparator through recorded outputs

`scripts/eval-spacy/run.sh` runs `segment.py` offline in the existing Python BookNLP venv (read-only,
with HOME and every cache redirected into `.work/eval-spacy`). It writes
`literarynlp-eval/src/test/resources/spacy/spacy-segmentation.json`: derived data from the invented
fixtures only, recording the spaCy and model versions, the model licence and sources (OntoNotes 5,
ClearNLP conversion, WordNet 3.0) and the SHA-256 of the input fixtures. `SpacyComparisonTest` fails if
the fixtures change after recording, then scores the recorded output with the same `SegmentationScorer`.
Sentence spans are trimmed of whitespace and whitespace tokens are dropped, as the core does. Two
configurations are recorded: `parser` (tok2vec + parser; checked identical to the full default pipeline)
and `senter`.

| Set | spaCy | Cases with every sentence right | Gold boundaries found (system) | Token cases | Core |
|---|---|---|---|---|---|
| dev | parser | 22/25 | 43/45 (44) | 1/3 | 25/25, 45/45 (45), 3/3 |
| dev | senter | 21/25 | 42/45 (43) | 1/3 | |
| confirmation | parser | 20/23 | 40/42 (41) | 1/3 | 22/23, 42/42 (43), 3/3 |
| confirmation | senter | 18/23 | 39/42 (41) | 1/3 | |

The parser gets every abbreviation case right (the senter splits after "Capt."). It still splits "“Come
here!”" / "she cried.", joins consecutive quoted utterances, and does not split Japanese. It uses Penn
Treebank contractions ("Do" + "n’t", "You" + "’ll") and splits "’Tis" into "’" + "Tis", against the
core's literary token policy. Story paragraphs identical to the core: parser 32/35 and 29/30, senter
34/35 and 30/30. All 48 core internal boundaries are found, with 4 extra splits for the parser (3 dev, 1
confirmation) and 1 for the senter. Recorded CPython time for the 65 paragraphs: 130 ms (parser) and 107
ms (senter), plus 131 ms and 110 ms to load the model. The core takes 0.14 ms in the JVM; the runtimes
differ, so compare only orders of magnitude. spaCy is a Python process, not a JVM dependency, so it
stays a recorded comparator.

## 3. LanguageTool: reject for names; not bundled for prose

`LanguageToolComparisonTest` runs `JLanguageTool` with every non-spelling rule disabled, en-GB (the
stories' spelling) and en-US, on every paragraph of both stories. Invented names are the gold PROPER and
TITLE mentions plus the labelled place names.

| | dev en-GB | confirmation en-GB |
|---|---|---|
| Flags | 13 | 18 |
| On invented names | 13/13 (Harrowgate 4, Mori 3, Ostwick 3, Marra 2, Zoë 1) | 13/18 (Rui 7, Okada 4, Varga 1, Renée 1) |
| Distinct name words flagged | 5/21 | 4/23 |
| Other words flagged | 0 | 5: "pedlar" 4× (a valid British spelling), "Bunkyū" 1 |
| Near-spelling pair | Mara/Marra: "Marra" flagged 2×, "Mara" 2nd of 8 suggestions: **caught** | Oskar/Oscar: neither flagged (both dictionary names): **missed** |
| Decomposed (NFD) forms flagged | 1 (Zoë in ch3.p2; the NFC Zoë passes) | 1 (Renée in c4.p6) |
| Core `EditorialChecks` | Marra → Mara (WARNING), with or without the setting | Oscar → Oskar (WARNING), with or without the setting |

en-US adds "grey" 2× and "travellers" (dev, 16 flags) and "harbour" 2× and "harbourmaster"
(confirmation, 21 flags). The core finds 2/2 labelled pairs and flags 0 identical or canonically
equivalent pairs (Kenji/Kenji, Hale/Hale, Rui/Rui, Lind/Lind, Zoë NFC/NFD, Renée NFC/NFD). LanguageTool
catches 1/2 pairs. On the other pair it cannot see the typo, because a dictionary word cannot be wrong
for it. Its name flags are mostly invented names that are spelled correctly, which is noise for a
novelist. It also treats NFC and NFD forms as different words.

Cost: language-en 6.8 brings 87 jars, 61,826,782 bytes (gRPC, Guava, protobuf, Jackson, Hunspell/JNA,
micrometer and more). Start-up (constructing the checker and loading the en-GB dictionary) takes 1.2 s,
and checking both stories takes 66 ms. LanguageTool 6.8 is built against Lucene 5.5.5 and OpenNLP 1.9.4.
Here its Lucene jars had to be excluded, because `lucene-backward-codecs` 5.x registers codecs Lucene 10
cannot load, and its OpenNLP was mediated to 2.5.14. Spell checking ran correctly on that class path;
other LanguageTool features were not exercised.

Decision: reject LanguageTool for names; the core's near-spelling check stays. For general prose,
LanguageTool is a full grammar and style checker that authors can run on their own, but it is LGPL,
heavy, and conflicts with other libraries. LiteraryNLP does not bundle it, and the core does not try to
be a dictionary spell checker.

## 4. Lucene: reject for in-scope lookup; defer for many-book search

`LuceneComparisonTest` indexes each dev paragraph as a document (positions and offsets) and runs phrase
queries next to the core `QuoteLocator`.

- **Repeated wording**: "The river keeps what it takes" appears in ch1.p8 and ch4.p3. QuoteLocator
  returns `Ambiguous` with 2 candidates and refuses to guess. Lucene returns 2 ranked hits: ch4.p3 scores
  5.96 and ch1.p8 3.61, so the top hit is chosen by BM25 length normalisation, not by any evidence of
  which passage was meant. Scoped to `ch4`, both give ch4.p3 (Lucene needs a chapter filter clause).
- **Curly against straight quotation marks**: the typed `"You'll want the crossing," Kenji said.` misses
  exactly. QuoteLocator then resolves it with folding to `ch1.p3[0,39)`
  `“You’ll want the crossing,” Kenji said.`. Lucene finds it only with a custom folding analyser
  (StandardTokenizer + LowerCase + ASCIIFolding); `StandardAnalyzer` finds 0 hits because it keeps ’ and
  ' apart. Its matched span `[1,38)` leaves out the opening quotation mark and the final full stop.
- **Altered punctuation**: "The river keeps; what it takes" is not in the text. QuoteLocator returns
  `NotFound`; Lucene returns 2 hits, because the analyser drops punctuation. Lucene therefore cannot
  certify that a quotation is verbatim, which is the locator's job.
- **Cost over many books**: 500 books (250 copies of each story: 17,250 paragraphs, 1,546,500 UTF-16
  code units) build an in-memory index of 1.6 MB in 218 ms. A top-10 phrase query takes 0.79 ms, against
  11.25 ms for QuoteLocator scanning every book exactly and 21.68 ms when it falls back to folding. The
  jars add 6.6 MB (lucene-core 4.8 MB, analysis-common 1.8 MB).

Lucene would add ranked full-text search across a large library (thousands of books, or relevance and
fuzzy queries). The cost is an index to build and invalidate on every edit, offsets to map back to exact
citations, and ranking that guesses where the core must refuse. At one book, or a few hundred, a linear
scan is fast enough. Deferred until cross-book search is a requirement; even then it would sit in front
of QuoteLocator, never replace it.

## 5. JGraphT: reject; kept as a test oracle

`JGraphTComparisonTest` builds a `Pseudograph` from `Analyzer.analyze(book).relationships()`, with an
identity-semantics edge per relationship, and compares `BFSShortestPath` with the core
`Relationships.path` for every ordered vertex pair.

- dev: 3 relationships ("Edith Hale SIBLING Edith Hale's brother", "Edith Hale's father PARENT_OF Edith
  Hale", "Edith Hale's father ALIAS Old Crow"), 4 vertices. Reachability and hop count agree on 16/16
  ordered pairs and the edge sequences are identical on 16/16, with raw ids and with the retrospective
  identity view.
- confirmation: 2 relationships, 4 vertices, 16/16 pairs agree (8 reachable, 8 identical sequences).
- Seeded synthetic graph (seed 20261222: 450 relationships over 284 vertices, 5000 sampled pairs): 5000/5000
  agree, 4878 reachable, all 4878 edge sequences identical. With every tenth entity folded into a
  neighbour, as an identity view does: 5000/5000.

The core's plain BFS is correct, and story graphs have a handful of edges. JGraphT adds 2.1 MB (with
jheaps and apfloat) and a dual EPL/LGPL licence for nothing the library needs. It stays in the harness as
an oracle for `Relationships.path`.

## 6. HeidelTime and Choco: reject; simple date arithmetic covers the cases

Neither was downloaded. HeidelTime is a rule-based temporal tagger; the brief gives GPL-3.0, and it needs
TreeTagger (a separately licensed binary with its own parameter files) for part-of-speech tags. The
TreeTagger dependency is corroborated locally by a comment in CoreNLP's `HeidelTimeAnnotator.java`
("TreeTagger doesn't run"). Choco is a constraint solver; the brief gives BSD-4-Clause. **Neither
licence could be verified locally**: there is no copy, POM or metadata of either on this machine.

`DateArithmeticCoverageTest` runs `Analyzer.analyze` and `Retrospective.of(book, FirstReading.read(book),
AuthorKnowledge.of(setting))` on the dev story, which runs `EditorialChecks.run`. It asserts each
qualification case (7/7):

1. Explicit date: "3 March 1871" → 1871-03-03.
2. Inferred year: "6 March" → 1871-03-06, a `YEAR_INFERRED` finding citing "5 March 1871" as `YEAR_SOURCE`.
3. A birth year does not reset the narrative year: still 1871 at "July" after "born in 1801".
4. Exact intervals: Harrowgate → Ostwick in 1 day against 3 required gives WARNING; Ostwick → Harrowgate
   in 4 days gives CONSISTENT.
5. Relative durations: "last year" is exact (365–366 days back). "Some days later" is vague (2–10 days)
   and stays an interval: Mara's return gives a 2–10-day journey against 3 required, so UNCERTAIN. This
   finding appears once the author answers the Marra/Mara spelling question as a typo, through the
   interview API; before that answer the journey is not checked rather than guessed.
6. Era date: "Meiji 4" is kept as written, never converted, and has no resolved date.
7. Age: born 1801, seventy in 1871, gives CONSISTENT.

HeidelTime would normalise expressions, but anchoring a vague span still depends on choosing the
reference date, and that choice, not the arithmetic, is where errors arise. Choco would solve interval
constraints, but every check here is a single subtraction between two dates or a closed interval. The
test also asserts that neither tool is on the class path.

## 7. Stanford CoreNLP: reference only

The local clone (`../CoreNLP`, v4.6.0 plus one commit) is read, never built. Since 0.2.0 its location is passed explicitly (`-Dliterarynlp.corenlp=<clone>` or `LITERARYNLP_CORENLP`); without it `CoreNlpReferenceTest` reports a skip, and a configured location that is not a clone fails. Its `LICENSE.txt` is the
GPL-3 text, its README says "GNU General Public License (v2 or later)", and the Maven Central POM of
4.6.0 declares GPL-3. A GPL component cannot ship inside the Apache-2.0 core.

Model weights: 0 model files in the clone. POS, NER, parsing and coreference load from
`stanford-corenlp-4.6.0-models.jar` (474,409,584 bytes) and `-models-english.jar` (444,735,270 bytes);
these sizes come from HTTP HEAD requests to Maven Central, and nothing was downloaded. English
`tokenize`/`ssplit` are rule-based and would need only the 9.2 MB code jar. That makes an offline
segmentation comparison technically feasible, but it was not run, because fetching CoreNLP or building
the clone is outside this task's permissions. `CoreNlpReferenceTest` records the licence and the absence
of models, and asserts that no CoreNLP class is on the class path. CoreNLP remains a design reference
(the archival Java BookNLP clone bundles `stanford-corenlp-4.1.0.jar`).

## 8. Deferred

- **RDF stores**: the analysis is already cited, id-keyed JSON per book. No cross-book linked-data or
  SPARQL requirement exists, and a triple store would add a schema and a query language without adding
  evidence.
- **Vector databases**: no embedding retrieval is in scope. Any similarity work (the optional ONNX
  module) covers one book's few thousand paragraphs in memory, with no need for an ANN index or a server.
- **Agent frameworks**: the library is deterministic, local and offline, with no hosted inference or
  provider calls. The author interview is an explicit question-and-decision log, not an agent loop.

## OpenNLP model provenance

Fetched by `scripts/setup-opennlp-models.sh` (opt-in `LITNLP_ALLOW_DOWNLOADS=1`) into
`.work/opennlp-models/`, with the details recorded in `.work/opennlp-models/MODELS.json`. Each jar's
SHA-1 is checked against Maven Central's `.sha1`, its SHA-256 against the value pinned in the script,
each `.bin` against `model.sha256` in the artifact's POM, and against the ASF `.sha512`.

| Artifact | URL | Size | SHA-256 |
|---|---|---|---|
| org.apache.opennlp:opennlp-models-sentdetect-en:1.3.0 | https://repo1.maven.org/maven2/org/apache/opennlp/opennlp-models-sentdetect-en/1.3.0/opennlp-models-sentdetect-en-1.3.0.jar | 27,930 | df415d97fc05b67e60c153fd401d6e9241d59674318a13a71453bc10d7824aa6 |
| ↳ opennlp-en-ud-ewt-sentence-1.3-2.5.4.bin | (inside the jar) | 20,061 | 4de58d12b09421003c8b1ba13e8b58ec533b28e1f22a65272119dc0993d333e8 |
| org.apache.opennlp:opennlp-models-tokenizer-en:1.3.0 | https://repo1.maven.org/maven2/org/apache/opennlp/opennlp-models-tokenizer-en/1.3.0/opennlp-models-tokenizer-en-1.3.0.jar | 332,951 | da6f43749f37162917b30f95c4eebfbbb24952ba590c12ae314c99d84ac540b2 |
| ↳ opennlp-en-ud-ewt-tokens-1.3-2.5.4.bin | (inside the jar) | 326,080 | 95139111197ba9f1165fc12be8d4cbac05ea3912f995d167efa1a0e04e3e649a |

Licences, checked 2026-12-22: the models are Apache-2.0 (the ud-models-1.3 README on
downloads.apache.org: "These models are licensed under the Apache License, version 2.0"). The training
annotations, UD English EWT, are CC BY-SA 4.0 (LICENSE.txt and README "License: CC BY-SA 4.0" in
UniversalDependencies/UD_English-EWT).
