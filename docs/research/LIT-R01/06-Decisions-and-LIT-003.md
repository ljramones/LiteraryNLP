# 06 · Decisions and LIT-003

The evidence ids are rows of `05-Evaluation/results/case-results.v2.csv`, and the source ids are rows of `04-Sources-and-Rights.csv`. Nothing here has been implemented. Every change is a proposal for the project lead.

## 1. Honest assessment (before the questions)

LiteraryNLP's architecture is ahead of its reading.

**What holds under test (RUN):**

- **Author material stays out of the first reading.** Notes, synopses, explanations, settings and the titles of unwritten chapters never reach it. All ten channels are byte-identical (R07, X5–X7).
- **Prefix journals are stable.** A journal does not depend on later text (R06-O1, R08-O2).
- **Decisions survive negation correctly.** One notice, retry-safe, and the discussion stays closed (R11-O4, O5).
- **Citations bind to exact bytes,** with occurrence or context (X3, X4).
- **Determinism.** Everything is offline and deterministic.

No comparator offers the first item. Plotiar, Kenning and Quillgon put author material into their "reading" by design, or leak it.

**What fails (RUN):**

- The text reading is identical in 0.1.0 and 0.2.0. It derives no knowledge, testimony, reception, origin or obligation from prose.
- It merges two people who share a name (R01-O1).
- It treats reported speech as narration (R05-O2, R04-X1).
- It infers gender from honorifics and occupations (X2-DQ, R04-X2, X3-X1).
- It misreads an intact paragraph move as an edit, so a sound decision goes stale (R11-O3). This contradicts K5's "Passed".
- The 0.2.0 ontology could express every distinction the comparators make. Nothing populates it from text.

**The belief tested.** The working belief was that remembering years of collaboration while still reading independently is uncommon. That is **false as a market claim**: Plotiar ships both halves for $5–12 a month (DOC). The narrower claim survives: memory is kept *provably* out of the reading, offline. It is defensible only for the isolation infrastructure, not for reading quality.

**The falsifier.** The product claim is falsified if either of these happens:

1. A qualified local model reader (LIT-003), run on the frozen R01–R12 fixtures, does not raise MUST recovery above the rules baseline (21 of 42 for 0.2.0) while keeping zero disqualifiers and byte-identical prompts across the hidden-material variants (R07, X5–X7).
2. Author-isolated reading produces no author-visible difference from Plotiar-style bible-informed reading on the same fixtures, which would make isolation a cost without a benefit.

## 2. Dispositions

| Source | Idea | Disposition | Reason (evidence) |
|---|---|---|---|
| Plotiar [plotiar-lore-character-change] | Knowledge rows (Stance; How; Learned from; false belief with alternative) | **Retain current design** | The ontology already has `Uptake.mode`, `Ground` stages and `Proposition` alternatives (03 §1). The gap is population, not types. |
| Plotiar [plotiar-lore-character-change] | "The reader (a reveal)" planned by the author | **Implement independently (later, app layer)** | Keep the author's *planned* reveal separate from the *observed* disclosure position. Compare them in the author view only, never in the first reading. |
| Plotiar [plotiar-lore-canon] | Rejection remembered until the passage is rewritten | **Retain current design** | The ledger plus Alignment already does this (R11-O1, O4). D2 fixes the move case. |
| Plotiar [plotiar-lore-ai] | As-of and Secrets views | **Defer** (LIT-005 author view, EPI-04) | App presentation of existing scopes |
| Quillgon [repo-quillgon] | Two-sided twist scoring: a prediction before the reveal, matched after | **Use for evaluation** | LIT-003 model-reader harness. The reveal must be kept out of the reader; Quillgon's own reader leaks it (R08-O5, CODE). |
| Quillgon | Typed obligations | **Defer** (NAR rows, LIT-004+) | R10 shows no promise reading today |
| Quillgon | Monotone knowledge (`healKnowledge`) | **Exclude** | Forgetting and false belief are real (`Stage.RECALL`) |
| Kenning [repo-kenning] | Prefix filter before the model call | **Retain current design** | LiteraryNLP's isolation is stricter and tested. Kenning leaks unversioned fields (R06-O2, CODE). |
| Kenning | Substring quote check | **Exclude** | It splits graphemes (X4-O1 WRONG, CODE) |
| Kenning | Reveal display record | **Defer** (app) | Presentation only |
| Renard [repo-renard] | Dynamic windowed graphs | **Defer** (app; ideas only, GPL-3.0) | Visual aid for the author view |
| Renard, BookNLP [repo-booknlp] | Honorific gender priors; identical-name clustering | **Exclude** | Breaks the product frame (X2-O1 CODE; R01-O1 CODE) |
| BookNLP | Matched baseline run | **Use for evaluation** | Operator protocol in `05-Evaluation/REPRODUCE.md` §2; not run here |
| Trama [repo-trama] | Keyword promise resolution | **Exclude** | Wrong on R10-O2, O3, O6 and X1 (CODE) |
| Trama | "No analysis without citations" discipline; run-to-run diff | **Retain current design** | LiteraryNLP already requires citations and keeps journals |
| StoryCanon [repo-storycanon] | Retrieval-time prefix filter; forget with reason | **Exclude** (no licence; ideas already covered) | Its fallback can show non-source "excerpts" (CODE) |
| Scrivener Assistant [repo-scrivener-assistant] | Binder UUID → item key; synopsis and notes → private roles | **Implement independently** (adapter outside the core) | It must never write inside the `.scriv` bundle (`base_manager.py:77-85`) |
| W3C selectors, Hypothesis fuzzy anchoring [w3c-annotation-model] [hypothesis-fuzzy-anchoring] | Fall back from position to context | **Implement independently** (D2) | R11-O3 |
| OmniToM [omnitom-repo] [omnitom-hf] | Seven-dimension belief annotation | **Use for evaluation** (MIT) | A coverage checklist for LIT-003. Public, so never sealed. |
| LitBank [litbank-repo] | Coreference and entities | **Use for evaluation** (CC BY 4.0) | Same-name and coreference regression set (public) |
| PDNC [pdnc-repo] | Quotation attribution | **Defer** | No licence; gender metadata must be stripped before any use |
| EvolvTrip [evolvtrip-repo] [evolvtrip-hf] | Dynamic ToM triples | **Exclude** | No licence; labels generated from annotated thoughts (leakage) |
| ReverieMem / KBF-QA [arxiv-2606.25632] | Recall-plus-refusal metric | **Use for evaluation** (metric design only) | The data is unavailable (UNKNOWN) |
| TimeChara [timechara-arxiv] | Future, past-presence and past-absence error taxonomy | **Use for evaluation** (taxonomy) | The novels are not included |
| MEI [mei-paper] | Author-supplied cast | **Retain current design** | `Setting.approvedAliases` (X7) |
| REMU, Readerfold, PWA, Novelcrafter | Cloud whole-manuscript readers | **Exclude** as dependencies | Manuscript exposure; no isolation (DOC) |

## 3. Recommended changes (at most three)

### D2 · Within-item moves align as MOVED. **Blocker** for the 0.2.0 claim that decisions survive revision (K5)

| Field | Content |
|---|---|
| Problem | A premise paragraph moved intact inside the same item is classified EDITED (moved to the end) or SPLIT (moved to the start). A sound decision becomes STALE and raises a notice. Every MOVED test moves text across items. |
| Evidence ids | R11-O3 (RUN); diagnostic table in `05-Evaluation/RUN-LOG.md`; `AlignmentTest#aMovedParagraphAcrossItemsKeepsLineage`; `RevisionScenarioTest:136` |
| Current behaviour | `Alignment.align` diffs tokens at the old position first and returns EDITED or SPLIT. `Alignment.relocate` already returns MOVED for both. `Ledger.applicabilityOf` keeps a MOVED, position-insensitive premise APPLIED (`Ledger.java:455-461`). |
| Smallest intervention | In `align`, when the verdict would be EDITED or SPLIT and the anchor's exact quote plus paragraph context occur exactly once elsewhere in the same item, return MOVED with the relocated target. This reuses `relocate`'s uniqueness rule. |
| No-new-API alternative | A documented integration rule: callers run `relocate` before `fold`. Weaker, because every caller must remember it. |
| Owner | Core maintainer (revision package), after LIT-002A closes. Session 1 owns LIT-002A now. |
| Dependencies | None |
| Data exposure | None (offline, in-memory) |
| Compatibility | Behavioural. Journals that recorded EDITED for such moves would refold to MOVED, so this needs a release note. The K5 row should read Partial until it is fixed. |
| Effort | Small: one branch in one method plus three tests (a judgement, not measured) |
| Disconfirming evidence | A real edit that leaves an identical copy of the paragraph elsewhere in the item would be misread as a move. Mitigation: require that the old position no longer holds the quote. |
| Falsifiable acceptance case | R11-A gives MOVED, then ledger evidence MOVED and applicability APPLIED with zero notices. Moving to the start also gives MOVED. Inserting text before the premise still gives SHIFTED. R11-B still gives EDITED and STALE with one notice. Two identical premise paragraphs give AMBIGUOUS. All 11 existing `AlignmentTest` cases pass unchanged. |
| Rights | Own code. The idea comes from public standards (W3C Recommendation; Hypothesis blog), with no code copied. |

### D3 · Remove honorific and occupational gender cues. **Blocker** for the product rule "never infer gender from names, honorifics or cultural stereotypes"

| Field | Content |
|---|---|
| Problem | The entity gender field depends on honorifics (Mrs. gives FEMALE, Mr. gives UNKNOWN). Occupational nouns (ferryman, watchman, postman, master, seamstress, governess, maid and others) assign gender by stereotype. CLM-05 records only the honorific half. |
| Evidence ids | X2-DQ (RUN, disqualifier); R04-X2, X3-X1 (RUN); `Lexicon.java:196-205`; `CastAnalyzer.java:368-382, 598-606` (CODE) |
| Current behaviour | `collectGenderCues` adds HONORIFIC and GENDERED_NOUN cues. The noun list mixes kinship terms (mother, uncle) with occupations. |
| Smallest intervention | Drop the HONORIFIC cues, and drop the GENDERED_NOUN cues for occupational and status nouns. Keep pronoun-referential evidence, and keep only kinship nouns that state the referent's gender in the text, such as "his mother". |
| No-new-API alternative | Keep computing the cues but never write them to the entity gender field. Expose them only as a diagnostic marked "not used". |
| Owner | Core maintainer (cast analyzer); the project lead decides whether this lands before LIT-003 |
| Dependencies | None. Interacts with pronoun-compatibility filtering (`CastAnalyzer.java:285-304`), because fewer genders mean more pronoun candidates and more AMBIGUOUS links. |
| Data exposure | None |
| Compatibility | Visible output change for 0.1.0 consumers: more UNKNOWN genders and possibly more ambiguous pronouns. `ReleasedBehaviourTest` characterisation fixtures may need regeneration (flagged for the project lead). |
| Effort | Small to medium: lexicon split, cue removal, fixture regeneration |
| Disconfirming evidence | If removal makes pronoun resolution much worse on public data (LitBank), the cue was doing real work. That would argue for the diagnostic-only alternative, not for keeping the inference. |
| Falsifiable acceptance case | The X2 Mr and Mrs variants produce identical cast and journal JSON except for the title text. In R04, the ferryman's gender is UNKNOWN. In X3, the watchman's gender is UNKNOWN. In R12, Halloran stays FEMALE (from "her"). The renaming test passes. |
| Rights | Own code |

### D1 · Two people with the same name are not merged silently. **Enhancement**

| Field | Content |
|---|---|
| Problem | "a second Ines Varro, the harbourmaster's grandmother" is LINKED to the first Ines Varro by OTHER_SAME_NAME. No question is raised, and the merged entity takes the grandmother's attributes. |
| Evidence ids | R01-O1, R01-O2, R01-O6, R01-X2 (RUN); BookNLP and Renard behave the same (CODE) |
| Current behaviour | Identical full names link deterministically. |
| Smallest intervention | A determiner pattern ("a second", "another", "a different", "the other", "the elder/younger" plus the full name) blocks the automatic link. It raises an identity question with both candidates, asserting neither SAME nor DIFFERENT. |
| No-new-API alternative | Keep linking, but raise an AMBIGUOUS identity question for any repeated full name that carries a distinctness marker |
| Owner | Core maintainer (cast analyzer) |
| Dependencies | K4 (occurrence-level referent ids, LIT-003) for a full solution |
| Data exposure | None |
| Compatibility | One more question in rare cases; no schema change |
| Effort | Small |
| Disconfirming evidence | Figurative use: "she was another Ines Varro" is a narrative parallel, not a second person. The intervention must ask, not assert DIFFERENT. Any fixture where it asserts DIFFERENT is a failure. |
| Falsifiable acceptance case | R01-B: the p2 mention is not LINKED, one identity question names both, and p3 is AMBIGUOUS. R01-A is unchanged (three LINKED). A figurative control ("she was another Ines Varro") gives a question or no change, never DIFFERENT. |
| Rights | Own code |

**Considered and not recommended now:**

- **D4, topic-aspect canonicalisation (INT-06, R11-O6).** It needs the LIT-003 question producer first. Test it there.
- **D5, REPORTED stance for speech complements (R04-X1, R05-O2).** It is real, but the model reader in LIT-003 supersedes it. If the rules stay, the abstaining alternative is cheaper.

## 4. Answers to Q1–Q7

1. **Strongest comparable system.** Plotiar (DOC) is the closest product: durable author memory, As-of reading, re-finding passages after revision, and knowledge rows with How and Learned from. Quillgon (CODE) is the strongest open-source design, with an authored graph plus a per-scene simulated first reader.
2. **What survives, what was overlooked, what is overdesigned.**
   - *Survives:* author-isolated first reading; the revision-aware ledger with single notices; exact citation; offline determinism; the ontology's breadth as a target.
   - *Overlooked:* within-item moves (K5); occupational gender; speech-complement stance; same-name distinctness; silent accent folding in CLI `cite` (X4-X1); closure depending on a canonical aspect (INT-06); the difference between a planned and an observed reader reveal.
   - *Overdesigned for now:* ontology types with no producer, such as ten `Stage`s, five `Axis` values and Transition carries. Add no further types until LIT-003 shows that a reader can populate the existing ones from text.
3. **At most three changes.** D2 (blocker), D3 (blocker) and D1 (enhancement), in §3.
4. **Honest assessment and falsifier.** See §1.
5. **Placement.**
   - *Core (JDK-only):* D1, D2 and D3; alignment, ledger, quote binding, ontology.
   - *Optional (local-model providers):* the LIT-003 reader that populates `Uptake`, `Ground` and `Proposition` from text.
   - *App:* Scrivener adapter; As-of and Secrets author views; planned-versus-observed reveal comparison; dynamic graphs.
   - *Harness:* the R01–R12 fixtures and controls; the BookNLP operator protocol; OmniToM and LitBank evaluation; two-sided twist scoring; the stochastic protocol.
6. **Defensible public claim.** Today: "LiteraryNLP reads a manuscript chapter by chapter without ever seeing the author's notes, synopses or decisions, and proves it byte for byte. Each author decision is tied to the exact passage it rests on and re-checked when the text changes. It runs offline in Java with no models." Do **not** claim these:
   - that remembering an author while reading independently is unique (Plotiar ships it);
   - that it understands what characters know (it does not, from text);
   - that it never infers gender from honorifics (false until D3).
7. **The single next experiment.** Run a qualified local model reader (LIT-003, offline on the M4 Max) on the frozen R01–R12 and X1–X7 fixtures:
   - five runs each, with hashed prompt bytes;
   - a byte-identity check on the prompts for the hidden-material variants;
   - scoring by `05-Evaluation/PROTOCOL.md`.

   It passes only if MUST recovery rises above 21 of 42 with zero disqualifiers in any run. That tests the falsifier directly.

## 5. LIT-003 recommendation

Proceed with LIT-003 on these terms:

1. **Order.** Land D2 and D3 (and D1 if cheap), or carry them as named known failures, before model-reader work. Otherwise LIT-003 measures a model on top of known rule errors.
2. **First gate is population.** The first acceptance gate is text-derived `Uptake`, `Ground` and `Proposition` on public invented fixtures (this suite), scored per component, before any interview ranking (INT-02) or coaching.
3. **Sealed set.** It must be curated independently. Everything in LIT-R01 is public-development material, ineligible for blind scoring, and its author (this session) is not independent. Cover these areas:
   - within-item moves;
   - reworded closed questions (INT-06);
   - same-name strangers;
   - reported-speech complements;
   - honorific and occupation gender controls.
4. **Data.** Use OmniToM (MIT) and LitBank (CC BY 4.0) for public regression. Do not use EvolvTrip labels (no licence; leakage) or PDNC gender fields. KBF-QA is unavailable.
5. **Stochastic reporting.** Use the protocol in `05-Evaluation/REPRODUCE.md` §3: report the outcome distribution per row, and count any disqualifier in any run.

## 6. Changes flagged for the project lead (not made)

- TRACEABILITY **K5**: change Passed to Partial until D2 lands. The evidence text should say that MOVED is shown only across items.
- TRACEABILITY **CLM-05**: widen it from "honorific gender cue" to "honorific and occupational or status gender cues" (R04-X2, X3-X1).
- TRACEABILITY **INT-06**: add that closure holds only for a structurally identical topic aspect, and that a reworded aspect opens a new topic (R11-O6).
- CLI `cite`: show when a match needed accent folding (`QuoteLocator.Resolved.folded`; X4-X1). This is a small enhancement, outside the three.
- `CastAnalyzer`: places and ships offered as person candidates for "She" (R01-X2 Kettle Lane; R09-X1 Kessa, Meridian). This is a known reading weakness, for LIT-003.
