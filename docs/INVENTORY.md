# Reference inventory and capability map

The workspace holds peer clones next to `LiteraryNLP/`. They were found by their git roots and
build manifests and used as read-only reference material. None of them was modified; each working
tree was clean when checked.

| Clone | Revision (commit date) | Licence file | Build manifest | Role here |
|---|---|---|---|---|
| `book-nlp` (archival Java BookNLP, ca. 2014) | `7a09e01` (2021-11-21) | **none** | `build.xml` (Ant) + checked-in `book-nlp.jar` | Read only |
| `booknlp` (Python BookNLP 1.0.7) | `3d900fc` (2024-07-12) | MIT | `setup.py` | Name clustering ported; run in isolation for reference outputs |
| `CoreNLP` | `e31428cdf` (2026-09-27) | GPL | Maven | Licence and approach reference only |
| `opennlp` | `4c046a50f` (2026-12-21) | Apache-2.0 | Maven | Source reference; the published 2.5.14 jars were used in `literarynlp-eval` |
| `languagetool` | `2eb40f4d726` (2026-12-22) | LGPL (COPYING.txt) | Maven | Source reference; published 6.8 jars used in `literarynlp-eval` |
| `spaCy` | `cb8edd439` (2026-12-09) | MIT | `setup.cfg`, `pyproject.toml` | Source reference; a pinned 3.7.5 wheel ran in an isolated venv |

## Archival Java BookNLP (`book-nlp`)

38 Java files in package `novels`. Runtime needs Stanford CoreNLP 4.1.0 and its models (downloaded
separately, GPL), MaltParser 1.7.2, liblinear/libsvm, Guava 14, Trove and others in `lib/`, and 47 MB
of model files in `files/` (coref weights, Malt and Stanford models, supersense).

| Component | Files | Capability | Decision |
|---|---|---|---|
| Pipeline driver | `BookNLP`, `BatchBookNLP`, `Book`, `Token` | Tokenise, tag, parse, then annotate a book | **Replace** (Java 25 pipeline with source-exact citations) |
| Syntax | `annotators/SyntaxAnnotator` | Stanford POS + NER, MaltParser dependencies | **Replace** with rule-based segmentation; OpenNLP and spaCy **benchmarked** as comparators |
| Character clustering | `annotators/CharacterAnnotator`, `BookCharacter`, `entities/*` | Name variants ("Tom", "Tom Sawyer", "Mr. Sawyer") → one character | **Port** the newer Python version of this algorithm instead (MIT, documented) |
| Quotation speaker | `annotators/QuotationAnnotator`, `Quotation` | Speaker of each quote | **Replace** with cautious attribution that can abstain |
| Pronoun coreference | `annotators/CoreferenceAnnotator`, `training/TrainCoref`, `EvalCoref` | Log-linear pronoun resolution with trained weights | **Replace** (rules plus abstention); the weights are not reused |
| Supersense tagging | `supersense/*`, `annotators/SupersenseAnnotator` | WordNet supersenses | **Defer** (not needed for the four questions) |
| Character features | `annotators/CharacterFeatureAnnotator` | Agent/patient/possessive/modifier words per character (ACL 2014 model) | **Defer** |
| Optimisation | `optimization/*` (OWL-QN, sparse regression) | Training | **Defer** |

No code was taken from this repository: it has no licence file and links GPL components.

## Python BookNLP (`booknlp`)

22 Python files under `booknlp/`. It requires torch, tensorflow, spaCy 3 and transformers. The small
pipeline uses three model files (entities, coref and speaker; sha256 in
`reference/python-booknlp/models.sha256`) on Google BERT miniatures pinned in `hf-snapshots.txt`.

| Module | Capability | Decision | Java counterpart |
|---|---|---|---|
| `english/name_coref.py` | Name clustering: variants, subset pruning, recency-weighted assignment, overlap merge | **Port** (faithful mode) | `cast/BookNlpNameClusterer` |
| `english/entity_tagger.py`, `tagger.py`, `common/crf.py`, `layered_reader.py` | Nested entity and event tagging (BERT + CRF) | **Replace** for person mentions with rules; **defer** for other entity types, events and supersenses | `cast/MentionExtractor`, `events/EventExtractor` |
| `english/litbank_coref.py`, `bert_coref_quote_pronouns.py` | Neural coreference | **Replace** (cautious rules); **benchmarked** through imported outputs | `cast/CastAnalyzer` |
| `english/litbank_quote.py` | Quote detection | **Replace** (curly and straight marks, US double or UK single style chosen per book, nested quotes) | `text/QuoteDetector` |
| `english/speaker_attribution.py`, `bert_qa.py` | Neural speaker attribution | **Replace** (rules with abstention); **benchmarked** | `cast/CastAnalyzer` (attribution) |
| `english/gender_inference_model_1.py` | Referential gender: aligns characters with nearby pronouns (IBM Model 1 EM), with optional per-name priors from a hyperparameter file | **Replace without the name prior**: gender comes only from text cues (honorifics, gendered nouns, appositions) and is used only to exclude candidates | `cast/CastAnalyzer` |
| `common/pipelines.py`, `english/english_booknlp.py` | Orchestration, output files (`.tokens`, `.entities`, `.quotes`, `.supersense`, `.book`) | **Replace**; outputs **imported** for comparison | `booknlp/BookNlpImport` |
| `common/b3.py`, `calc_coref_metrics.py`, `sequence_eval.py` | Evaluation | **Replace** with scorers that count wrong links and abstentions | `eval/*` |

## Capability map for the commission's four questions

| Question | Capability | Source | Java status |
|---|---|---|---|
| 1. Who appears; which names may be the same person; where is it ambiguous? | Mentions, cautious name linking, identity proposals (never merged), first-reading journals | Cautious design is new; faithful clustering ported from Python | Done; measured |
| 2. Who spoke each line, who could have heard it, what is unknown? | Quote attribution with candidates, addressees, "not hearers", abstention | New rules; BookNLP compared | Done; measured |
| 3. Which spellings or dates merit an editorial question? | Spelling candidates, travel/age/season/era checks, promises, year inference | New | Done; measured |
| 4. What did the first reading suggest before a revelation changed it? | Per-chapter journals with no author knowledge, retrospective with causes | New | Done; leakage test passes |
