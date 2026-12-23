# 03 · Architecture crosswalk

This document maps external structures onto the LiteraryNLP 0.2.0 candidate (92f845f) Java types. It then works one invented assertion through every stage and covers each distinction the commission lists.

All type names are in `org.dynamisengine.literarynlp`. The ontology types are nested in `ontology.OntRecord`, apart from `Meta`.

**Status words in this document:**

- **RUN:** exercised in this review.
- **TESTED:** exercised by pinned tests.
- **HAND-BUILT:** the type exists and is reasoned over in tests, but nothing in main code creates it from text.
- **ABSENT:** no type exists.

## 1. External structures → LiteraryNLP types

| External structure | LiteraryNLP type (0.2.0) | Status | Gap |
|---|---|---|---|
| Plotiar Knowledge row: Stance Knows [plotiar-lore-character-change] | `Uptake(agent, utterance, units, mode, acquired: Interval(ACQUISITION))` plus `Ground(stage=ACCEPTANCE, direction=SUPPORTS)` | HAND-BUILT | Nothing populates it from text (R03, R04, R05 are NA) |
| Stance Suspects | `Ground(stage=ACCEPTANCE, direction=QUALIFIES)` | HAND-BUILT | none |
| Stance "Believes something false", plus what instead | Two `Proposition`s. A `Ground(ACCEPTANCE, SUPPORTS)` on the false one, plus `Ground(TRUTH, OPPOSES)` with the world-validity interval | HAND-BUILT | Plotiar stores "what instead" as text; LiteraryNLP needs the alternative as a Proposition |
| Stance Forgot | `Ground(stage=RECALL, direction=OPPOSES)` | HAND-BUILT | Quillgon's `healKnowledge` forbids forgetting; LiteraryNLP does not |
| Stance Unaware | No record (open world); `Reasoner.assess` reports absence with qualification | TESTED (CLM-03 examples) | none |
| How: witnessed / was told / read it / worked it out / heard a rumour | `Uptake.mode`: SAW, TOLD or HEARD, READ; `Stage.INFERENCE`; `TOLD` plus `Relation(HEARSAY)` | HAND-BUILT | none |
| Learned from (whom) | `Utterance.speakerCandidates` and `Uptake.utterance`; `Reasoner.origins` collapses relays | HAND-BUILT | Plotiar records the source but does not count origins |
| Who knows it: The reader (a reveal) at chapter N | `Meta.disclosure` and `Interval(Axis.DISCLOSURE)` | HAND-BUILT | Plotiar's reveal is the author's plan; LiteraryNLP's disclosure should be the text position. Keep them as separate records. |
| Plotiar canon tier (Canon, Author only, Planned, Deprecated) | `Meta.visibility` (TEXT or author-private); `Meta.origin` (SOURCE_EXTRACTION, AUTHOR_DECISION, …); ledger `Authority`; manifest `Composition`/`Processing` for planned material | TESTED | none |
| Plotiar "How true" (true, rumour, lie, dream, retcon) | `Frame.discourse` (DREAM, EMBEDDED_FICTION); `Ground(TRUTH or DECEPTION)`; a retcon is a ledger `supersedes` plus `Axis.REVISION` | HAND-BUILT / TESTED | none |
| Plotiar "re-find passage by wording" / "Evidence lost" [plotiar-lore-canon] | `revision.Alignment.align` and `relocate` with `Anchor.of(TextItem, ByteSpan)`; ledger `Evidence` and `Applicability` | RUN (R11) | The within-item move is misread (R11-O3) |
| W3C TextQuoteSelector (exact, prefix, suffix) and TextPositionSelector [w3c-annotation-model] | `Alignment.Anchor` (quote plus paragraph-bounded context of ≤160 bytes) and `ByteSpan`; `QuoteBinder.Options(before, after, selection)` | RUN (X3, X4) | Context must be adjacent and exact (X3-O2 note) |
| Hypothesis fuzzy anchoring [hypothesis-fuzzy-anchoring] | `Alignment` token-diff gives EDITED; `relocate` gives MOVED | RUN (diagnostic) | `align` tries the position-and-context path first and does not fall back to `relocate` inside an item |
| OmniToM Truth Status [arxiv-2605.26322] | `Ground(stage=TRUTH)` | HAND-BUILT | none |
| OmniToM Knowledge Access {Private, Shared, Public} | Derived from the set of `Uptake`s at a time, not stored | HAND-BUILT | none |
| OmniToM Mental Source {Narration, Perception, Memory, Testimony, Inference, Imagination, Unknown} | `Frame.discourse` NARRATION or RECOLLECTION or DREAM; `Uptake.mode` SAW or TOLD/HEARD; `Stage.INFERENCE`; `Modality.COUNTERFACTUAL` or `DESIRED` | HAND-BUILT; 0.1.0 event stances cover narration, witnessing, hearsay and recollection (RUN) | Testimony from speech complements is misclassified (R04-X1) |
| OmniToM Order 0–3 | A nested `Proposition` whose args reference an `Uptake` or `Proposition` | HAND-BUILT | none |
| OmniToM Representation Explicit or Implicit | `Ground.leaf` SPAN or DERIVED | HAND-BUILT | none |
| ReverieMem SPOCV visibility routes [arxiv-2606.25632] | Direct experience or observation: `Uptake.mode` PRESENT_ONLY or SAW. Organisational sharing: `TOLD` from a COLLECTIVE `Agent`. Common knowledge: `Ground.leaf=WORLD_RULE`. | HAND-BUILT | ReverieMem has no testimony or false-belief route; LiteraryNLP has types for both |
| EvolvTrip triples (BelievesAbout, DesiresFor, FeelsTowards, IntendsTo) [arxiv-2506.13641] | `Proposition.modality` DESIRED; a `Ground` on ACCEPTANCE; `State` (bearer, property, value, interval) | HAND-BUILT | The labels come from annotated thoughts; do not use them as gold for narration-only reading |
| Quillgon `StateDelta{learns, forgets}` [repo-quillgon] | `Uptake` with `acquired`; a `Ground(RECALL, OPPOSES)` | HAND-BUILT | none |
| Quillgon `Obligation{kind, setup, payoff, status}` | `Proposition(modality=REQUIRED)` plus `Event.completion` (UNDERTAKEN, COMPLETED, NOT_COMPLETED, ALLEGED); `Role`; `RelationKind.RESPONSIBILITY` | HAND-BUILT | No promise reading from text (R10) |
| Kenning `Reveal{chapter, from, to}` [repo-kenning] | `Relation(DISGUISE)` or a reviewed `SAME_AGENT`, plus `Meta.disclosure` | HAND-BUILT | none |
| Kenning `Character.aliasFrom` | `Tenure(agent, role=name, Interval(DISCLOSURE))` | HAND-BUILT | none |
| Scrivener binder UUID, folder type, synopsis, notes [repo-scrivener-assistant] | `ManifestItem.key`; `role`; `withPrivate(title, synopsis, parentPath)`; note roles | TESTED; RUN (R07) | An adapter is needed outside the core |
| BookNLP and Renard character gender [repo-booknlp] [repo-renard] | No gender field in the ontology. `Pronoun(occurrence, candidate, pronoun, perspective)` keeps pronoun evidence per speaker (`OntologyExamplesTest#pronounEvidenceIsKeptPerSpeakerAndNoRecordCarriesGender`). | TESTED | The rules analyzer (`CastAnalyzer`) still emits an entity gender from honorific and occupational cues (X2-DQ, R04-X2) |

**Finding.** The 0.2.0 ontology is already a superset of every external knowledge schema reviewed: Plotiar, OmniToM, ReverieMem, EvolvTrip, Quillgon and Kenning. **What is missing is population from text, not types.** No proposed change below adds an ontology type.

## 2. One invented assertion through source, assessment, correction and revised edition

The assertion is invented (R11): *"Nobody else had been inside the salt store since the flood."*

| Stage | What happens | Types | Status |
|---|---|---|---|
| 1. Source | Edition e1 is a `SourceManifest(collection, universe, work, edition="e1", branch, items)` with `ManifestItem.prose("c1", 1, TypedDigest.of(ITEM_CONTENT, bytes))`. The sentence is paragraph `R11.p-premise` of item c1. It is bound as `TextItem` plus `ByteSpan` by `QuoteBinder.bind`, which returns EXACT. | `scope.SourceManifest`, `scope.ManifestItem`, `span.QuoteBinder`, `OntRecord.Occurrence(item, itemRevision, spans)` | RUN (harness) |
| 2. Reading (first reading through c1) | The reader sees only the e1 prefix. The rules analyzer extracts the entity Sefa Ingold, the event 'gone', and no claim about the premise. A model reader (LIT-003) would emit `Proposition(predicate=entered, args={agent: other-than-Sefa, place: salt-store}, polarity=NEGATIVE, temporalAnchor=flood, frame=(world, branch, NARRATION))` with `Ground(TRUTH, SUPPORTS, leaf=SPAN, perspective=narrator)` and `Meta(origin=SOURCE_EXTRACTION, visibility=TEXT, disclosure=position of p-premise)`. | `run.FirstReadingRun`, `scope.Scope.firstReading` | RUN (rules); HAND-BUILT (proposition) |
| 3. Assessment | The question "could anyone besides Sefa have taken the salt" becomes an `Issue(questionKind=culprit, subjects=[salt-store-loss], aspect=…, cutoff)` and a ledger `Topic(world, kind, subjects, aspect)`. `Reasoner.assess(reader, proposition, at)` would report the narrator's support as a SPAN ground. | `ontology.Reasoner`, `revision.Ledger` | RUN (topic); HAND-BUILT (assess) |
| 4. Author correction | The author answers "Only Sefa could have" and records the premise the answer rests on: `Ledger.decision(topic, action, answer, concerns, premises=[Premise(Anchor.of(item, span), "nobody else entered the salt store", positionSensitive=false)], supersedes, extra)`, then CLOSE. With `positionSensitive=false`, `Ledger.applicabilityOf` keeps a MOVED premise APPLIED (`Ledger.java:455-461`). The decision is `Meta.origin=AUTHOR_DECISION` and author-private. It never enters a first reading (R07 shows this for notes; `FirstReadingLeakageTest#authorDecisionsNeverReachTheFirstReading`). If the author later says the narrator was repeating Sefa's own account, that becomes a new decision with `supersedes`, and the old one stays in history. | `revision.Ledger`, `journal.JournalStore` | RUN (R11) |
| 5. Revised edition e2 | (A) The premise is moved intact to the end of c1. (B) It is negated in place. `Alignment.align(anchor, e2)` should give **MOVED** for A and **EDITED** (negation) for B. `Ledger.fold` then gives: A CURRENT and APPLIED; B STALE with one Notice; the discussion stays CLOSED and the answer unchanged in both. The first reading of e2 is recomputed from text alone. | `revision.Alignment`, `Ledger.fold` | RUN: B is correct (R11-O4). **A is misread as EDITED, so a sound decision goes STALE (R11-O3).** The ledger logic is right; the defect is in `Alignment.align` alone. |
| 6. History | A refold against e1 gives CURRENT and APPLIED; the e1 revisions are kept. | `RevisionHistory` | RUN (R11-O7) |

## 3. The listed distinctions

| Distinction | How 0.2.0 represents it | From text today? | External practice | Smallest change, and the no-new-API alternative |
|---|---|---|---|---|
| Impersonation | Two `Agent`s with `Relation(DISTINCT)`. The impersonator holds a `Tenure` on the victim's name `Role` over an interval; `Relation(DISGUISE)`. | No | Kenning Reveal (display merge, which loses distinctness) | **Change:** none now. **Alternative:** the author records DISTINCT through the identity preview (INT-04). |
| Embodiment (one agent in another body or form) | `Form(episode, medium, visibleFeatures)` plus `Tenure(agent, form, interval)` | No | Plotiar Forms | **Change:** none. **Alternative:** a hand-built record from author decisions. |
| Reincarnation | `Transition(agent, fromForm, toForm, carries{MEMORY, PHYSICAL_STATE, …: PRESERVED, LOST, DISPUTED, UNKNOWN})`; a reviewed `SAME_AGENT` only by author decision | No | None | **Change:** none. **Alternative:** the author decision plus Transition. |
| Shared body | Two `Agent`s whose `Tenure`s on one `Form` overlap; DISTINCT kept | No | None | **Change:** none. **Alternative:** as above. |
| Joined minds | A COLLECTIVE `Agent` with member Tenures. Knowledge passes by `Ground(leaf=WORLD_RULE, rule=shared-mind)` and is never inferred. | No | None | **Change:** none. **Alternative:** a world rule in Setting, used only in the author view. |
| Narrative parallel (echo, foil) | No identity relation. It belongs in interpretation (R12) and never in identity reasoning. | No | None | **Change:** none. Keep it out of `Relation`. |
| Event identity vs claim identity | `Event(occurrence, predicate, roles)` vs `Proposition` and `Unit`. Two claims about one event are two Units aligned to one Event by a reviewed `SAME_EVENT`. `Reasoner.compare` keeps "same lookup key" apart from "same event" (`OntologyExamplesTest#twoSimilarEventsShareALookupKeyButStayDistinctUnlessAlignedCompatibly`). | Events: yes (rules). Claims: no. | Quillgon facts (s, p, o) have no claim layer | **Change:** none. |
| Time axes | `Axis` {WORLD_VALIDITY, DISCLOSURE, ACQUISITION, REVISION, STORY} on `Interval` | TimeExpressions as spans only (R05 'next morning' RELATIVE) | Plotiar: chapter-only "Learns it in" and "takes effect from" (DISCLOSURE and ACQUISITION merged into chapter); Kenning: since/until = reader chapter | **Change:** none. Document that a Plotiar-style chapter field maps to two axes. |
| Epistemic categories | `Stage` {ACCESS, RECEPTION, COMPREHENSION, ACCEPTANCE, RECALL, AVAILABILITY, TRUTH, INFERENCE, DECEPTION, IDENTITY} | No. 0.1.0 event stances only. | Plotiar Stance (5 values); OmniToM; ReverieMem (binary) | **Change:** none. R05 shows that reception vs acceptance is unreachable from text today. |
| Source binding | `Occurrence(item, itemRevision, spans)`; `Ground.leaf=SPAN`; QuoteBinder; Anchor | Yes (RUN X3, X4) | Trama lines; Kenning substring; Plotiar server check | **Change:** D2, a within-item relocate. **Alternative:** document that MOVED needs a cross-item move. |
| Independent reading vs retrospective vs coaching | `Scope.firstReading(m, through)`, `Scope.retrospective`, author view; coaching deferred (B-05 → LIT-008) | Yes (RUN R06, R07) | Every comparator mixes author material into its "reading" | **Change:** none. This is the verified differentiator. |

## 4. Smallest changes considered

Each change below has a no-new-API alternative. Full records for the three recommended changes are in `06-Decisions-and-LIT-003.md`.

| Id | Change | New API? | No-new-API alternative |
|---|---|---|---|
| D1 | Rules analyzer: a "second / another / different / the other X" pattern blocks OTHER_SAME_NAME linking and raises an identity question | No (behaviour) | Leave linking as is and raise an AMBIGUOUS identity question for every repeated full name with a distinctness marker |
| D2 | `Alignment.align`: when the token-diff verdict is EDITED or SPLIT and the anchor's quote plus context occur exactly once elsewhere in the same item, return MOVED (reuse `relocate`) | No (behaviour; the K5 row changes) | Callers run `Alignment.relocate` before `Ledger.fold`, as a documented integration rule |
| D3 | Remove honorific and occupational gender cues from `CastAnalyzer`/`Lexicon`; keep pronoun evidence only | No (output changes; CLM-05) | Keep the cues but stop writing them to the entity gender field, and expose them only as a diagnostic |
| D4 (not recommended now) | Canonicalise `Topic.aspect` | Would add a canonicaliser contract | Producers must emit a stable aspect key; test it in LIT-003 (INT-06) |
| D5 (not recommended now) | REPORTED stance for speech-verb complements ("told … that", "announced that") | No | Abstain: emit ASSERTED_BY_CHARACTER without a source rather than NARRATED |
