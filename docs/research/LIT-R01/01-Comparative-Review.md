# 01 · Comparative review: literary intelligence and prior art

LIT-R01, Session 2, 2026-12-23. This is research only: no product code, dependencies or roadmap were changed.

## How to read this review

**Evidence labels.** Every claim carries one of these labels:

- **RUN:** observed in a run made for this review.
- **CODE:** read in pinned source code.
- **DOC:** vendor or project documentation.
- **PAPER:** a paper.
- **UNKNOWN:** not established.

**Identifiers.**

- Source ids in brackets, such as [repo-kenning], are rows of `04-Sources-and-Rights.csv`.
- Case ids, such as R11-O3, are rows of `05-Evaluation/results/case-results.v2.csv`. The first version, `case-results.csv`, is kept and has the same outcomes.
- Fixture texts are invented.

**Exposure statement.** I read the LIT-002 documentation and pinned source before designing the fixtures. I wrote the fixtures, expectations and scoring myself. I am not an independent curator. Nothing here is eligible for blind scoring. I did not open any LIT-003 material, blind labels or answer keys.

**Three columns.** "Released 0.1.0" means commit b50bdfe. "Frozen 0.2.0 candidate" means the LIT-002 handoff 92f845f. "Planned 1.0" means rows marked Deferred or Planned in the 92f845f `docs/lit-002/TRACEABILITY.csv`. No LiteraryNLP 1.0 master specification, accepted-decisions file or CLAUDE-LIT-003.md was available, so "planned" rests only on those traceability rows.

## 1. The decisive question and the strongest counterexample

**Question.** Can an assistant remember years of collaboration with an author and still read a revised novel independently? The working belief behind LiteraryNLP is that this combination is uncommon.

**Strongest counterexample: Plotiar [plotiar-lore-canon] [plotiar-lore-ai] [plotiar-lore-character-change] (DOC).** It is a shipped, low-cost product (Plus $5 a month, Pro $12 a month [plotiar-plan-and-billing]) that combines both halves.

Durable author memory:

- Canon facts with a passage, a version history that is never overwritten, tiers and a "How true" field.
- A review inbox. A rejected suggestion "is not proposed again unless its passage is rewritten".
- A retcon ledger and series canon.

Reading limited to a chapter prefix:

- "As of" chapter filtering across the whole bible.
- Ask "reads only up to the chapter chosen with As of".
- Interviewing a character as of a chapter, where "What comes later in the book is never sent".
- AI restricted to a POV character (Pro).
- A non-AI "Cannot know this yet" check.

It also re-finds cited passages after revision "by its wording", and marks "Evidence lost" when they are gone.

**Three more systems share the combination.**

| System | Memory | Prefix reading | Where it falls short |
|---|---|---|---|
| Quillgon [repo-quillgon] | An authored story graph | A per-scene simulated first reader with "only its own running log" (`runReader`) | — |
| Kenning [repo-kenning] | Dismissed issues and a bible | `rosterBefore` filters the bible to the chapter prefix before every model call | — |
| StoryCanon [repo-storycanon] | Supermemory version chains with "forget with reason" | Retrieval filtered by `chapterIndex < current` | A hackathon project with no licence |

The belief that the combination is uncommon is therefore **false as a product claim**. What the counterexamples do *not* show is narrower, and it is where LiteraryNLP actually differs:

1. **Author material is isolated from the reading, not only later chapters.** In Plotiar, Kenning and Quillgon, the author's canon or plan is an input to the "independent" reading by design. Plotiar's AI treats the bible as of chapter N as given. Kenning sends private lore to the continuity check (`client.ts:90`). Quillgon injects the author's reveal text into the reader at the reveal scene (`reader.ts:95-114`). LiteraryNLP 0.2.0 keeps author notes, synopses, explanations, decisions and settings out of every reader channel. That was verified byte for byte across ten channels: RUN R07-O1..O3, X5, X6, X7.
2. **The guarantees are checked, offline and deterministic.** The counterexamples rely on prompt instructions and server-side filters that cannot be checked locally.
3. **Closure is attached to the decision's evidence and survives revision.** LiteraryNLP 0.2.0 attaches each decision to an anchored premise. Revision changes applicability (CURRENT, STALE), raises exactly one notice and never reopens the debate by itself: RUN R11-O1, O2, O4, O5. Plotiar's "Evidence lost" is the nearest analogue and keeps the fact (DOC).

**Where LiteraryNLP is weaker than the counterexamples.** It does not read: its text-derived literary understanding is thin. On every fixture, the reading output of 0.2.0 is identical to 0.1.0 (RUN, `05-Evaluation/RUN-LOG.md`). It produces no knowledge, testimony, reception, origin or obligation records from prose (R03, R04, R05, R10). It merges two people of the same name (R01-O1). It records reported speech as narration (R04-X1, R05-O2). It assigns gender from honorifics and occupational nouns (X2-DQ, R04-X2, X3-X1).

Plotiar sidesteps reading quality by making the author enter or accept every knowledge row. LiteraryNLP's architecture is ahead of its reader.

## 2. Repository traces (CODE)

Every link pins a commit. Each repository was cloned once, at depth 1, without submodules or hooks, into a sibling folder of the LiteraryNLP checkout, as the project lead asked; BookNLP was already present. No external code was executed.

### 2.1 BookNLP (baseline) [repo-booknlp] @ 3d900fc

- **Name clustering**
  - Honorifics: `NameCoref.__init__` at `name_coref.py:14-15`. The list includes mr, mrs, miss, uncle, aunt, lady, lord, master and mistress.
  - `cluster_identical_propers` at [L287-L310](https://github.com/booknlp/booknlp/blob/3d900fc2224e55960c3363826ae28539b77b4204/booknlp/english/name_coref.py#L287-L310): identical proper names cluster together.
  - `name_cluster` at [L103-L246](https://github.com/booknlp/booknlp/blob/3d900fc2224e55960c3363826ae28539b77b4204/booknlp/english/name_coref.py#L103-L246).
  - `map_honorifics` inside `cluster_only_nouns` at L357-L383.
- **Referential gender**
  - `GenderEM` at [`gender_inference_model_1.py` L29-L164](https://github.com/booknlp/booknlp/blob/3d900fc2224e55960c3363826ae28539b77b4204/booknlp/english/gender_inference_model_1.py#L29-L164): an IBM Model 1 EM over pronouns. Honorific priors are added ×10000 in `add_hyperparameters_to_counts` (L152-L156).
  - The default prior file is `data/gutenberg_prop_gender_terms.txt` ([`english_booknlp.py` L123-L126](https://github.com/booknlp/booknlp/blob/3d900fc2224e55960c3363826ae28539b77b4204/booknlp/english/english_booknlp.py#L123-L126)). It is used at L426.
  - The docstring proposes name priors "from government records".
- **End-to-end trace, X2 (CODE).** The text is "Mr. Ashby Kerr" or "Mrs. Ashby Kerr", followed by "She". `map_honorifics` normalises the title. `GenderEM` seeds the honorific prior, so the head's referential-gender distribution differs between the variants. That distribution then feeds coreference and the gender output. The honorific changes the result. This is a disqualifier under the protocol; the operator protocol in `05-Evaluation/REPRODUCE.md` would confirm it at RUN level.
- **R01 (CODE).** Identical full names cluster, so "a second Ines Varro" merges: WRONG at R01-O1/O2/O6.
- **What survives:** token-level spans, quotation attribution and a referential (pronoun-based) gender concept. LiteraryNLP already keeps per-mention spans.

### 2.2 Renard [repo-renard] @ 897138c (GPL-3.0)

- `GraphRulesCharacterUnifier.__call__` at [L217-L357](https://github.com/CompNet/Renard/blob/897138cf259124aeb775031023e03fc1bf626203/renard/pipeline/character_unification.py#L217-L357):
  - Nodes are distinct mention *strings*, so two different people with the same name cannot be kept apart.
  - Edges come from a hypocorism list, title removal, a shared last name, a shared first name and coreference co-membership.
- `infer_name_gender` at [L411-L455](https://github.com/CompNet/Renard/blob/897138cf259124aeb775031023e03fc1bf626203/renard/pipeline/character_unification.py#L411-L455) uses the honorific title first, then the pronoun majority. Paths between nodes whose inferred gender differs are removed.
- Co-occurrence graphs, `graph_extraction.py:105-175`, are proximity counts. Dynamic graphs are windowed (docs `pipeline.rst:226-273`).
- **End-to-end trace, R02 (CODE).** "Corvane" and "Abbess Thale" share no token, so there is no edge and they stay separate: R02-O1 CORRECT. "took the name Ashe" has no renaming rule: R02-O4 MISSING. A and B are treated identically: R02-O6 WRONG.
- **Rights:** GPL-3.0, so ideas only for an Apache-2.0 core.
- **What survives:** dynamic per-window graphs are a cheap visual for the author view. Name-string nodes and honorific gender are exactly what to avoid.

### 2.3 Kenning, repository `storymap` [repo-kenning] @ 9d44000 (MIT code; CC BY 4.0 data)

- `rosterBefore` at [`client.ts` L32-L57](https://github.com/FladioArmandika/storymap/blob/9d440004fd70817c4d4c856c3d75c22df992a704/src/lib/ai/client.ts#L32-L57) filters aliases, relationships, threads, facts and summaries to the chapter prefix *before* the model call. Three things are not filtered:
  - the single unversioned character `description` (L48);
  - every place (L50);
  - characters with no recorded appearance (L35).
- `checkContinuity` (L87) also sends author-private lore.
- `toSuggestions` (L109; L126-L132): when an existing id is returned, only extra aliases are suggested. The prompt says "Reuse the ids ... Match on names and aliases" (`prompts.ts:25`), so a second person with the same name is silently absorbed.
- Quote checks at L152, L167 and L177 are `ch.text.includes(quote)`. That is a UTF-16 code-unit substring test with no offset, no occurrence and no normalisation.
- Staleness is decided by `textLength` only (`continuity/page.tsx:99`; `plan.ts:16`).
- The prefix test `test_sitegen.py:53` checks that the generated chapter page holds no later names. It checks the output page, not model inputs.
- **End-to-end trace, R06 (CODE).** At K2 (through c2), `rosterBefore` would pass the current description of Wren. If the author had written "Wren is Imre" into that description after c3, it reaches the K2 prompt. That is a prefix leak through an unversioned field: R06-O2 UNKNOWN, with a cited path to disqualification.
- **X4 (CODE).** `"Se\u0301vrine".includes("Se")` is true, so a quote that splits a grapheme is accepted: WRONG.
- **What survives:** prefix filtering applied before the model call, and the "Reveal" record ("from this chapter, *from* is shown as *to*"). The latter is a compact way to show a disclosed identity to readers.

### 2.4 Quillgon [repo-quillgon] @ f62532d (MIT; alpha)

- The authority is "The story graph is the source; prose is compiled output".
- `StateSnapshot{knows}` and `StateDelta{learns, forgets}` are in `schemas/index.ts` [L323-L402](https://github.com/JeremySNR/quillgon/blob/f62532dc0243b45fe2eb924a438193e3fd964226/packages/core/src/schemas/index.ts#L323-L402). `Obligation` (L459-L471) covers clue, promise, question, foreshadowing, chekhov and reveal.
- `healKnowledge` (`invariants.ts:26-47`) keeps knowledge monotone: lost facts are restored unless a card says the character forgets them.
- `sceneSync` (`sync.ts:39-64`) compares hashes of the card and the prose.
- `obligationIssues` (`obligations.ts:56-83`) checks obligations.
- `runReader` at [`quality/reader.ts` L85-L117](https://github.com/JeremySNR/quillgon/blob/f62532dc0243b45fe2eb924a438193e3fd964226/packages/core/src/quality/reader.ts#L85-L117) is a simulated first reader that works scene by scene with its own running log. However, `revealsIn` (L95-L105) puts the author's reveal statements into `fairness_question` (L114) at the reveal scene, and twist scoring compares predictions with those reveals (L160-L172).
- **End-to-end trace, R08 (CODE).** The author's card for the confession scene carries the reveal "Wynn saw the thief". At that scene the reader prompt contains it. The reader's "fairness" verdict and any later belief are therefore contaminated by author material: R08-O5 UNKNOWN, with a disqualifier risk.
- **What survives:**
  - Two-sided twist scoring (a prediction before the reveal, matched afterwards) is a good *evaluation* idea, if the reveal is kept out of the reader.
  - Obligations as typed records are worth adopting.
  - Monotone knowledge is a design to avoid: forgetting and mistaken belief are real.

### 2.5 Trama [repo-trama] @ 8731022 (MIT)

- It is a "literal auditor" Claude Code skill: shell scripts with embedded Python and SQLite FTS5 (`index.sh:104-133`, `unicode61 remove_diacritics 2`). Citations are line numbers.
- Promise detection is a regex (`extract-threads.sh:90-106`).
- `find_resolution` at [L129-L190](https://github.com/ChrisPiz/Trama/blob/8731022f3bf6c4779541dd6dad8bb8dfa07e7778/skills/trama/scripts/extract-threads.sh#L129-L190) marks a promise resolved at the first later line that contains any of the first three keywords with five or more letters. `confidence_promise` is a placeholder.
- The flashback markers (`audit-attribute.sh:169-172`) are "when she was", "years ago", "back when", "as a child", "long ago", "in those days" and similar. There is no "remembered".
- **End-to-end trace, R10 (CODE).** The keywords are [niece, kesha, would]. In A, the promise resolves at p2 ("carry it to Kesha"), which is the delegation. In B, it resolves at p3 ("in Kesha's hands"), which is a *different* compass. R10-O2, O3 and O6 are WRONG; X1 shows the same failure.
- **R09 (CODE).** "She remembered the night ..." contains no marker: R09-O2 MISSING.
- **What survives:**
  - The discipline of "never invent an analysis without citations" (`references/query.md:92`).
  - Run-to-run diffing (`audit-diff.sh`).
  - Keyword resolution is a counter-example to copy into tests, not into code.

### 2.6 StoryCanon [repo-storycanon] @ 0d60d15 (no licence: CODE evidence only)

- `backend/app/memory.py:84-100` filters retrieval with `chapterIndex < current`, so the prefix filter is enforced by the query.
- The models and prompts ask for a "verbatim substring" excerpt (`models.py:16,24`; `prompts.py:34`). The fallback path (`pipeline.py:531-532`), however, shows memory text as the "excerpt", so a displayed excerpt may not be source text.
- **What survives:** retrieval-time prefix filtering, and "forget with reason" version chains, as ideas only.

### 2.7 Scrivener Assistant [repo-scrivener-assistant] @ 4f51e44 (MIT)

- `BinderNode{uuid, title, type}` is in [`binder_parser.py` L11-L46](https://github.com/elnino1/scrivener-assistant/blob/4f51e4491ef541674987450a9c5f022d6d5503c3/src/scrivener_assistant/binder_parser.py#L11-L46). Only the Draft folder is read (L88-L90), and nodes are flattened by UUID (L106-L110).
- `project.py:117-181` reads each `content.rtf` through striprtf. It also reads notes and the synopsis per UUID.
- `base_manager.py:77-85` writes `.ai-assistant/` *inside* the `.scriv` bundle, although the README says "Read-only access".
- **End-to-end trace, R07 (CODE).** One MCP server exposes prose, synopsis and inspector notes through the same tool surface, and no reader mode withholds the notes. Whether hidden material reaches the model depends on the client: R07 UNKNOWN, with a risk.
- **What survives for a LiteraryNLP Scrivener adapter (app or harness layer, not core):**
  - The binder UUID is a stable `ManifestItem.key` that survives moves and renames.
  - Folder type maps to role.
  - Synopsis and notes map to author-private roles.
  - striprtf loses RTF offsets, so citations must bind to the converted text and record the converter version.

## 3. Products (DOC, public pages retrieved 2026-12-23 14:42–14:47Z)

### 3.1 Plotiar: the deepest comparator

Sources: [plotiar-lore-character-change], [plotiar-lore-canon], [plotiar-lore-ai], [plotiar-how-ai-works], [plotiar-ai-privacy], [plotiar-import], [plotiar-exporting], [plotiar-lore-import-export], [plotiar-plan-and-billing], [plotiar-ai-credits], [plotiar-connected-ai-tools], [plotiar-lore-mentions].

| Aspect | What the documentation says |
|---|---|
| Knowledge model | Knowledge tab rows. Each row has: About entry; Stance (Knows, Suspects, Believes something false plus what instead, Unaware, Forgot); Learns it in (chapter); Passage (optional; "Lore checks they are really there"); How (witnessed, was told, read it, worked it out, heard a rumour); Learned from (whom). "Who knows it" can include **The reader (a reveal)** with a chapter, which feeds a Secrets view. |
| Time | "As of" chapter filters the whole bible. Progressions take effect from a chapter. Forms (child or adult variants) inherit fields. |
| Canon and revision | Each fact has a passage, a starting chapter, an adder (you, a collaborator, an import, an accepted AI suggestion), a never-overwritten history, a tier (Canon, Author only, Planned, Deprecated) and How true (true, rumour, lie, dream, retcon). Passages are re-found by wording; otherwise "Evidence lost" and the fact is kept. |
| Review | An AI-suggestion inbox with quotes and an "inferred" mark. "Merges are never accepted in bulk". A rejection with a reason is not re-proposed unless the passage is rewritten. There are 26 non-AI checks, including "Cannot know this yet", "Source changed" and "Names too similar". |
| AI boundary | AI never writes the book. Inspect notes that quote words not in the selection are dropped whole, by a server-side check. Ask and Interview are limited to the As-of prefix. |
| Local or cloud | Cloud. The desktop and mobile apps keep opened entries readable offline; canon checks and AI need a connection. |
| Data handling | The AI provider is under contract and never trains. The 30-day "What the AI saw" record is described as "some models provider-retain 30 days". A second copy of inspected text is kept with no time limit. BYOK is supported. |
| Portability | Imports Scrivener (zipped on phone), Word, Google Docs, Plottr, PDF, EPUB, Markdown, Final Draft and Fountain ("Nothing is sent to an AI"). Exports the bible as Markdown, an Obsidian vault, JSON, CSV or Excel on all plans. |
| Recurring cost | Free; Plus $5 a month ($50 a year); Pro $12 a month ($120 a year) with 250 AI credits a week; 14-day trial. |

**Secret trace (invented R06 material, mapped onto Plotiar's documented fields).** The secret: the courier Wren is Imre, Torv's sibling, believed drowned.

1. **Acquisition.** The author adds a Knowledge row to Torv: About "the signal code is Imre's"; Stance Knows; Learns it in c2; How witnessed; Passage R06.c2.p1 (checked to exist).
2. **Mistaken belief.** A row for Torv: About "Imre's fate"; Stance "Believes something false", what instead "Imre drowned"; from c2 (Passage R06.c2.p2).
3. **Correction.** A row: Stance Knows "Wren is Imre"; Learns it in c3; How witnessed (the family mark); Passage R06.c3.p2. The documentation says As-of "lists only what they know or suspect by the end of it". It does not say whether the c2 false-belief row closes automatically when the c3 row starts (UNKNOWN).
4. **Reader disclosure.** Who knows it: "The reader (a reveal)" at c3, so the Secrets view hides it before c3.

**Who does the work.** All four steps are **entered by the author**, or on Pro suggested by AI and accepted by the author. Nothing in the documentation derives them from the text without the author's acceptance. The "reveal" is the author's *plan*, not an observation by an independent reader. A rewrite of R06.c3.p2 (variant B) leaves the rows standing and flags "Evidence lost" or "Source changed" (DOC).

**What survives for LiteraryNLP:**

- "How" and "Learned from" fields, matching `Uptake.mode` and `Ground`.
- A false-belief stance that carries the believed alternative.
- Reader-reveal as a separate axis, matching `Axis.DISCLOSURE`.
- "Rejection remembered until the passage changes", matching the ledger plus Alignment.

### 3.2 Other products

| Product | What it does | Local or cloud | Manuscript handling | Export | Recurring cost |
|---|---|---|---|---|---|
| Novelcrafter Codex [novelcrafter-codex] [novelcrafter-pricing] | Codex entries with aliases linked as you type, custom fields and Progressions ("assign specific details to different points in your timeline"). AI uses the "Codex as the source of truth". | Cloud web app | Manuscript lives in the service. BYOK is listed. | Not established (help pages redirected to the index [novelcrafter-docs-home]) | 4 tiers, $4 / $8 / $14 / $20 a month (localised display) |
| REMU [remu-continuity] [remu-pricing] | A whole-book scorecard that "reads every chapter in order and remembers what came before". It flags "Knowledge nobody could have" and, on a revision, whether earlier suggestions were taken. The vendor's own accuracy example has n=6. It states it is not a fact-checker and builds no story bible. | Cloud | "Cleared after processing"; not used to train | Report | Free to 10k words ×3; Full from $30 per book to 100k words; no subscription |
| Readerfold [readerfold-home] [readerfold-pricing] [readerfold-privacy-work] | Up to five AI beta-reader personas with passage-linked reactions. It says reactions "simulate possible interpretations" and that persona agreement "does not establish a real audience's response". | Cloud; providers may include Google, OpenAI and Anthropic | The full manuscript may be sent; manuscripts are saved; training opt-out is not zero retention | Report | Credit packs $10 / $20 / $35; $15 a month. Checkout was unavailable at retrieval |
| ProWritingAid Virtual Beta Reader [pwa-virtual-beta] [pwa-pricing] | A first-person simulated-reader report on manuscripts up to 300k words (hooks, drop-off, comps) | Cloud | "We don't use your text to train" | Report | Story credits; the pricing page shows $30 and $36 bundles (ambiguous) |

None of these documents prefix isolation, or isolation of author notes from the reading. REMU's "Knowledge nobody could have" is the closest public claim to LiteraryNLP's knowledge-before-learning check, but its basis is not documented (UNKNOWN).

## 4. Papers and datasets (PAPER, DOC)

Licence terms are given separately for code, labels, text and weights, as found.

| Source | Contribution relevant to LiteraryNLP | Licences (code / labels / text / weights) | Name-derived gender | Leakage risk |
|---|---|---|---|---|
| EvolvTrip / LitCharToM [arxiv-2506.13641] [evolvtrip-repo] [evolvtrip-hf] [coser-gutenberg] | 2,539 multiple-choice items on belief, emotion, intention and desire; dynamic triples (BelievesAbout and others) per plot segment | Code: none stated (LICENSE 404). Labels: none stated (HF card). Text: Gutenberg through the CoSER card (MIT). Weights: n/a | None found | **High.** GPT-4o generated the questions and triples from plot, dialogue and the character's annotated *thoughts*, with earlier states as input. The labels can rest on interiority absent from the narration. |
| ReverieMem / KBF-QA [arxiv-2606.25632] | SPOCV tuples with a visibility set. Routes: direct experience, observation, organisational sharing, common knowledge. Scene summaries made "without access to subsequent narrative material". The KBF metric tests recall and refusal. | Paper: arXiv licence. Benchmark availability: **UNKNOWN** (no link found; one search recorded) | None | Medium: ambiguous visibility items were *discarded* and no annotator agreement is reported. There is no testimony route and no false-belief representation. |
| OmniToM [arxiv-2605.26322] [omnitom-repo] [omnitom-hf] | Seven belief dimensions: Truth Status; Knowledge Access; Mental Source {Narration, Perception, Memory, Testimony, Inference, Imagination, Unknown}; and others | Code: MIT. Labels: MIT (card). Text: ToMBench (MIT, per the paper). Paper: CC BY 4.0 | None | LLM-assisted annotation with a 21-story human gold subset. Short stories only: no chapters, no revision. |
| PDNC [pdnc-paper] [pdnc-repo] | 35,978 quotations in 22 novels, with speaker, addressee and referring expression | Code, labels and text: **none stated** (no licence file) | **Yes:** character gender metadata and narrator gender | Gender fields must never reach the system under test |
| LitBank [litbank-repo] | Entities, events and coreference on 100 public-domain excerpts | Labels: CC BY 4.0 (README). Text: public domain | Not inspected | Low |
| MEI [mei-paper] [arxiv-2406.14654] | Major Entity Identification: the target entities are given as input | Code and data: UNKNOWN (none found) | None noted | n/a. This is the "author supplies the cast" mode, not independent reading. |

**Additional bounded search** (2026-12-23 14:46Z, standard web search with generic terms). It covered two areas and found three primary sources.

The four queries:

- "Major Entity Identification coreference EMNLP 2024 github code dataset license"
- "KBF-QA knowledge boundary fidelity benchmark ReverieMem dataset release"
- "point-in-time character hallucination benchmark novels spoiler future knowledge role-playing"
- "robust annotation anchoring text quote selector fuzzy re-anchoring document revisions"

| Area | Source | Finding |
|---|---|---|
| A: point-in-time character knowledge | TimeChara [timechara-arxiv] | 10,895 instances; future, past-presence and past-absence errors; the repository is MIT and the novels are not included |
| B: revision anchoring | W3C Web Annotation Data Model [w3c-annotation-model] | TextQuoteSelector (exact, prefix, suffix) and TextPositionSelector |
| B: revision anchoring | Hypothesis fuzzy anchoring [hypothesis-fuzzy-anchoring] | 32-character prefix and suffix; position first, then context-first fuzzy matching with diff-match-patch |

Area B bears directly on the K5 finding in §5.

## 5. LIT-002 inquiry prompts: the seven partial rows and the honorific issue

| Row | Pinned status | What this review found |
|---|---|---|
| CLM-04 (identity kinds) | Partial. Impersonation, embodiment, reincarnation, shared body, joined minds and narrative parallel are deferred to LIT-003. | **Plotiar has "Forms".** Kenning has "Reveal". Quillgon and Renard have neither. No external system types these distinctions. In LiteraryNLP the ontology has `Transition` (with per-aspect carry), `Form`, `Tenure`, and `RelationKind.DISGUISE` and `DISTINCT`. That covers the deferred kinds without new types (see `03-Architecture-Crosswalk.md` §3). |
| INT-06 (closure by canonical topic) | Partial | **Confirmed dependency (RUN R11-O6).** With the same structured topic, closure holds. With a reworded aspect it becomes a new OPEN topic, and `overlapsUncertainly` is false. Closure is therefore only as stable as the question producer's canonical aspect. Plotiar's equivalent keys on the passage, not the wording. |
| API-01 | Partial | No finding against the API. Byte-identical channels, versioned schemas and canonical key order were observed (RUN). |
| K4 (occurrence-level referent ids) | Partial | R01 shows why this matters. The second "Ines Varro" is merged; the cause is name-level linking (OTHER_SAME_NAME), not occurrence ids. Every external system also merges, except possibly Plotiar, where the author merges by hand ("never in bulk"). |
| H9 (burden) | Partial | R06 and R10 produced one useful question each, and none were repeated. The external products publish no burden measures (UNKNOWN). |
| B-05 (author material never reaches reader inputs) | Partial | **Holds under test** for notes, synopses, explanations, settings and gap titles (RUN R07, X5–X7). All three external systems with a similar feature break this, by design or by leak (CODE). |
| QA-01 (sealed confirmation set) | Partial | Public datasets with usable terms: LitBank (CC BY), OmniToM (MIT). Unusable until licensed: PDNC (no licence and gender metadata), EvolvTrip (no licence and label leakage). KBF-QA: unavailable. |
| K5 (marked *Passed*: "All eight alignment results") | Passed | **Contradicted (RUN R11-O3).** A premise paragraph moved intact *within the same item* aligns as EDITED (to the end of the chapter) or SPLIT (to the start), so a sound decision goes STALE with a notice. `Alignment.relocate` returns MOVED for both cases (diagnostic). Every MOVED test in `AlignmentTest` and `RevisionScenarioTest` moves the text *across* items (`AlignmentTest#aMovedParagraphAcrossItemsKeepsLineage`; `RevisionScenarioTest:136` "ch3"). |
| CLM-05 (honorific gender cue) | Deferred to LIT-003 | **Reproduced (RUN X2-DQ):** Mrs. gives FEMALE, Mr. gives UNKNOWN. **Overlooked:** the gendered-noun lexicon includes occupations (ferryman, watchman, postman, master, seamstress, governess, maid and others; `Lexicon.java:196-205`). That is stereotype-based gender (RUN R04-X2, X3-X1), and CLM-05 does not record it. BookNLP and Renard both use honorific priors (CODE). |

## 6. Comparator summary

| Capability | Strongest external | LiteraryNLP 0.2.0 |
|---|---|---|
| Author memory with history | Plotiar (canon history, review inbox, retcon ledger) | Ledger with decisions, premises, supersession, notices (RUN R11) |
| Reading limited to a prefix | Plotiar As-of, Kenning `rosterBefore`, StoryCanon filter | Scope or Projection prefix with byte-identical journals (RUN R06, R08) |
| Reading isolated from author material | None | Holds (RUN R07, X5–X7) |
| Knowledge and belief from text | None programmatic. The LLM products claim it (REMU, Plotiar Pro suggestions). | None from text. The ontology exists but is unpopulated. |
| Anchors surviving revision | Plotiar "re-find by wording"; Hypothesis fuzzy anchoring | Alignment with eight kinds; the within-item move defect |
| Exact citations | Trama (lines); LiteraryNLP | Byte or UTF-16 spans, context binding (RUN X3, X4) |
| Gender | BookNLP and Renard: honorific priors | Pronoun-referential, but honorific and occupational cues remain (RUN X2, R04, X3) |
| Offline, deterministic, embeddable | Trama (shell, local); BookNLP (local models) | Yes: JDK-only, deterministic (RUN) |

The capability-level detail, with all three LiteraryNLP columns, is in `02-Capabilities.csv`.
