# 01 · Research synthesis

LIT-R02, "Computational epistemology, sensemaking and decision support". Written 2026-12-23. This document is organised around **design choices**, not around the literature.

**Evidence labels:**

| Label | Meaning |
|---|---|
| **[INS]** | Directly inspected by R02: the text was read, or the code was read at a pinned commit |
| **[STU]** | Reported by a study R02 read |
| **[VEN]** | Documented by a maintainer or vendor |
| **[R02]** | Derived in R02 |
| **[PRO]** | Proposed |
| **[UNK]** | Unknown |

**Citations.** `[Snn §x]` points to a row of [`06-Sources.csv`](06-Sources.csv), and the row gives a stable URL or DOI. Where a primary work was not readable without a paywall, its DOI was verified at doi.org and Crossref. Its content is then cited *as reported* by an inspected secondary source, and labelled that way.

## 0 · Terms

| Term | Meaning in this package |
|---|---|
| **Truth** | How the world, or the story world, is. In fiction, partly fixed by the published text and the author's decisions. In empirical domains, by nobody's say-so. |
| **Analyst support** | How strongly the evidence available to an analyst favours a proposition over its rivals: a likelihood ratio, an argument's acceptance status or a qualitative grade. Relative to the evidence, not to the world. |
| **Actor confidence** | A holder's own expressed certainty. It is part of the *content* of their testimony, not a measure of its reliability. |
| **Calibrated forecast** | A probability for a resolvable event, issued so that over many forecasts the stated frequencies match the outcomes. Assessable only with proper scoring rules over resolved outcomes [S43; S44]. |
| **Source family** | The records whose content traces, by production lineage, to one origin observation ([SC-07](03-Cases/01-Shared-Concepts-v1.md)) |
| **Conditional independence** | Reports R₁, R₂ are conditionally independent given H if P(R₁, R₂ \| H) = P(R₁ \| H) · P(R₂ \| H), and likewise given ¬H |
| **Perspective** | What a given holder had the opportunity to perceive, received, accepted and can recall, at a given time |
| **Revision vs update** | *Revision*: new information about an unchanged world. *Update*: the world itself changed [S03 §7.1, INS]. |
| **Retraction vs deletion** | Retraction adds a record withdrawing an earlier one, which stays visible. Deletion removes the record. Privacy erasure also removes derived copies. |
| **Sensemaking** | Iterative construction of an explanatory frame from fragments, including noticing anomalies and reframing [S15; S17; S18] |
| **Shared framework** | Code or contracts used by more than one product, which must therefore not depend on any one product's format or domain |

## 1 · Two findings that challenge the premise

The premise under test: a general reasoning framework, shared between analytic and literary work, would demonstrably improve on a simpler approach.

### P-1 · In the few controlled studies available, structured reasoning formats did not improve analysts' judgment; statistical pooling did, in one laboratory task

**Evidence:**

- **Mandel, Karvetski & Dhami 2018** [S20, abstract; §2.1 p. 610; p. 613; p. 616; INS; CC BY 3.0]: analysts trained in ACH were **not** more accurate than a control group. The control group was a little more accurate and more coherent, and both groups showed unpacking effects. [STU]
  - **The scope of the 61% figure.** Fifty early-career UK intelligence analysts (mean experience about 14 months; 25 per condition) completed **one** hypothetical task: four mutually exclusive hypotheses and 12 cues. Accuracy was the mean absolute error (MAE) against posteriors computed with naïve Bayes from the task's own parameters. It was not measured against real-world outcomes. [STU]
  - Coherentizing each analyst's judgments cut MAE by 35% (0.23 → 0.15). Averaging the coherentized judgments of all 50 analysts cut it by 61% (→ 0.09). [STU]
  - **The 61% describes a statistically pooled estimate, not any individual analyst's improved judgment.** The authors attribute most of the aggregation gain to variance reduction from averaging, comparable to what averaging random responses produced (p. 616). [STU]
  - **An R02 extrapolation the study did not test:** that similar post-processing would help in other tasks, against real outcomes, or for literary judgment. [R02]
- **Karvetski & Mandel 2020** [S21, abstract; INS; N = 227]: no coherence advantage for ACH. They report subadditivity and pseudo-diagnostic weighting, and conclude that the findings "do not support the claim that ACH is effective". [STU]
- **Whitesmith 2019** [S22]: ACH did not mitigate serial position effects or confirmation bias. Only the abstract was inspected (via search). [STU, abstract only]
- **Dhami et al. 2024** [S23, Study 1 and Study 2; INS; CC BY 4.0]. The result is **mixed**:
  - with hypotheses in rows, confirmation bias fell;
  - the ACH-style evidence-by-hypothesis matrix gave no benefit;
  - most of 62 military analysts showed no confirmation bias to begin with. [STU]

**Contrary evidence:**

- ACH was never designed mainly as an accuracy booster. Heuer presents it as a way to make reasoning explicit and auditable [S19, ch. 8; not re-read in R02].
- ICD 203 demands visible alternatives and sourcing as a *standard of practice* [S16 D.6.a, D.6.e; INS].
- Auditability is a legitimate goal even without an accuracy gain. None of the studies tested auditability or the detection of copied evidence, which is where case A shows a structure adding value.

**R02 reading [R02]:**

- The published evidence supports *lineage and auditability* as the case for structure.
- It does not support *better conclusions*.
- The controlled evidence is small: four studies, all laboratory tasks. It does not support selling a framework on better reasoning. That conclusion is an R02 extrapolation from those studies, not a finding of any one of them.

### P-2 · The central quantity, independent corroboration, is not computable from structure when dependence is unknown

**Evidence:**

- **Case A4** [R02; [calc](03-Cases/calc/calc.py)]: with only per-report reliabilities, the Fréchet bounds on the joint likelihood are 0 ≤ P(all+ | H) ≤ 0.8 and 0 ≤ P(all+ | ¬H) ≤ 0.1. The joint ratio is therefore unbounded.
- **Copy detection in data integration** [S29 §1; INS]: dependence is inferred *statistically*, from shared false values, and the authors list unknown copiers, unknown direction and copiers with their own data as open challenges. [STU]
- **Clemen & Winkler 1985** [S31]: positive dependence among sources limits the value of their combined information. DOI verified; known from its title and abstract only, not inspected. [UNK beyond the abstract]

**Consequence [R02].** The quantity a reasoning framework would most like to report, how many independent lines support a claim, depends on **lineage discovery**. That is a statistical or text-similarity problem, outside the reasoning core.

- A shared framework without lineage discovery reports bylines.
- A shared framework *with* lineage discovery depends on paraphrase and translation matching. In 0.2.0 that is absent: `Reasoner.compare` returns UNRESOLVED for any difference in predicate [S69, `ontology/Reasoner.java` `compare`; INS].

### Further challenges

**P-3, guarantees only in the limit.**

- Formal learning theory gives success *in the limit*, and a learner "may never be certain that the current answer is the right one" [S01 §1.1; INS].
- Identifiability results [S01 §3.3; S02] concern infinite data streams. They license no claim about a finite manuscript or a four-day incident. [INS, secondary for S02]

**P-4, nested belief is expensive in general.**

- Multi-agent public announcement logic: satisfiability is PSPACE-complete; event-model (EAL) satisfiability is NEXPTIME-complete [S06 §2.1, §3.3; INS].
- Standard epistemic logic suffers logical omniscience, attributing every consequence to every agent [S07 §5; INS].
- A general dynamic-epistemic engine is therefore the wrong tool for "who knows what" about forty characters.
- LiteraryNLP's bounded, per-holder stage chain is a resource-bounded alternative. It is already in the 0.2.0 ontology [S69, `ontology/OntRecord.java`; INS]. [R02]

**P-5, interpretation has no single ground truth.**

- Plank argues that human label variation is signal and that "the assumption of a ground truth" is often wrong [S52, abstract; INS].
- Aroyo & Welty make the same case for crowd annotation [S53; DOI verified, not inspected].
- Iser's reading process treats indeterminacy ("gaps") as constitutive of literary reading [S51; DOI verified, not inspected], and the hermeneutic tradition treats understanding as historically situated [S50 §§4.2–4.3; INS].
- A shared *truth-maintenance* core is therefore the wrong abstraction for half of the intended consumers. [R02]

**P-6, transfer.** In case D, the concepts that transferred are those LiteraryNLP already implements in its own packages. The concepts a second domain needs are ones the literary product does not ([change log](03-Cases/D-Transfer-Change-Log.md)). [R02; one invented case only]

## 2 · The research questions

### Q1 · Truth, support, confidence and calibrated forecasts

**What can be estimated when outcomes are sparse, delayed, disputed or unknowable?**

| Outcome situation | What can be assessed | What cannot | Sources |
|---|---|---|---|
| Resolved, many (engineering incidents over months) | Calibration and sharpness, scored with the Brier or log score | — | [S43; S44 §1; DOIs verified] |
| Sparse or delayed | **Coherence** (additivity, consistency with stated likelihoods), used as a proxy | Calibration (too few outcomes) | [S21 §1; INS] |
| Disputed (experts disagree about what happened) | Agreement distributions; the rationale for each side | A single truth score | [S52; INS] |
| Unknowable (a reading of a gesture) | Defensibility: textual support, and whether alternatives are preserved | Truth or calibration (no fact to resolve against) | [S50; S51; R02, case B] |

**Supporting evidence:**

- ICD 203 requires likelihood terms and confidence to be expressed separately and *never in the same sentence* [S16 D.6.e(2)(b); INS].
- Friedman et al. 2018: rounding forecasts to coarser categories costs accuracy, so numerical precision carries information [S45; DOI verified; title and abstract only].

**Contrary evidence:**

- In Mandel et al.'s single laboratory task, analysts' raw probability judgments were less accurate than the same judgments after coherentization (MAE 0.23 vs 0.15) [S20 p. 616; INS].
- So "store the analyst's number" is not "store a calibrated forecast".

**Design choice [PRO]:**

- Keep the four quantities in **separate fields**, and never derive one from another.
- Report calibration only where outcomes resolve.
- In the literary product, report **no probability on interpretations** at all. LiteraryNLP 0.2.0 already avoids numeric confidence on readings: its outputs are categorical statuses, ESTABLISHED / PRESUMED / POSSIBLE / DEFEATED / UNKNOWN / CONTRADICTED [S69 `Reasoner.StageStatus`; INS].

### Q2 · Information lineage

**Supporting evidence:**

- PROV-DM separates *derivation* ("a transformation of an entity into another, an update of an entity resulting in a new one, or the construction of a new entity based on a pre-existing entity") from *quotation* and *primary source* [S25 §5.2.1–5.2.4; INS].
- That is a lineage vocabulary that says nothing about support. Exactly that separation is needed: R11 *cites* R12, but was *derived from* R6 (case A).
- Dong et al. detect copying from shared false values [S29; INS].
- Case A derives that copies add nothing, that a shared sensor caps the joint ratio at the sensor's own, and that unknown dependence gives a scenario range [R02].

**Contrary evidence and limits:**

- Copy detection fails when sources are mostly accurate: shared *true* values are uninformative [S29 §1 challenges; INS].
- In a manuscript, "copying" is often deliberate echo, a motif, so literary repetition is not evidence of dependence in the analyst's sense. [R02]
- The imprecise-probability literature motivates interval bounds for exactly this situation, *unknown correlations*: precise marginals still bound conjunctions [S09 §2.5; INS]. In case A those bounds are too wide to be useful, because both lower bounds are 0.
- Information cascades can make independent-looking agents dependent through observation of one another [S48; DOI verified; not inspected]. No lineage metadata records this.

**What remains defensible when dependence is unknown [R02, case A4]:**

1. A range, under a stated structural assumption, from one family to *n* families.
2. If coordinated reporting is possible, the range starts at *no* support.
3. The next step is to **learn the dependence**: overlap, shared errors, timing, or "how did you know?". It is not to gather more reports.

### Q3 · Perspective

**Distinctions needed in the cases [R02]:**

- observation (SAW);
- assertion;
- testimony (relayed assertion);
- deception: a contrary belief plus a deceptive ground. The pinned `Reasoner` R8 refuses to call silence or error a lie [S69; INS];
- belief, ignorance and recollection (RECALL, AVAILABILITY);
- justified inference.

**The cost of nested beliefs.** It is exponential or worse in general (P-4). The cases needed **depth two at most**: "Ada does not know that Tobin knows" in case B.

**When is an attributed belief warranted? [PRO]** When the text, or the record, establishes opportunity and receipt, and gives positive grounds for acceptance. Opportunity alone warrants only "could know".

**Supporting:**

- The testimony literature distinguishes the transmission of knowledge from its generation, and asks what entitles a hearer to accept [S49 §§1–3; INS].
- LiteraryNLP's ACCESS → … → AVAILABILITY chain encodes the stages [S69; INS].

**Contrary:**

- Readers routinely attribute beliefs on thin evidence. That is how dramatic irony works, so a strict warrant rule under-reports.
- **Unresolved.** A reader may need both a *warranted* view and a *conventional* view: "the genre implies she heard".

### Q4 · Revision

| Need (from the cases) | Literature | Fit |
|---|---|---|
| Incompatible claims coexist (two time reports; endings X and Y) | Paraconsistent logics avoid explosion [S11 §3.5; INS]. Belnap's four values (told true, told false, both, neither) [S12; DOI verified]. The ATMS keeps several consistent contexts at once [S14; DOI verified; as described in the literature] | Good: endings as contexts or branches. 0.2.0 has `world` and `branch` in `View.reader` [S69; INS]. |
| Retraction by a holder | AGM contraction; recovery is disputed [S03 §2.3; S64; INS for S03] | Partial. AGM revises *one* agent's belief set. A private retraction changes one holder's state only. |
| Witness changes their mind | Iterated revision [S05; S03 §8; INS for S03] | Partial: the holder's state sequence is needed, not just the latest |
| Edited premise (the text changed) | **Update**, not revision [S03 §7.1; INS] | **Useful distinction** [R02]: a manuscript edit is an *update* (the story world changed); a later revelation is a *revision* of the reader's belief about an unchanged world. 0.2.0 separates them as the REVISION and STORY or DISCLOSURE axes. |
| Superseded hypothesis | Belief bases: derived consequences have no independent standing [S03 §5; INS]. The JTMS keeps justifications for each belief [S13; DOI verified] | Good: "dependent conclusions are flagged" is belief-base and TMS behaviour, which 0.2.0's `Ledger` implements for author decisions |

**Contrary:**

- AGM-style theory assumes logically closed belief sets, a single agent and a total entrenchment ordering [S03 §§1.2–1.3, 2.2; INS]. None of these holds for a reader's interpretations.
- Non-prioritised revision, where input may be rejected [S03 §6; INS], fits the author better: the author may reject the system's reading.

### Q5 · Sensemaking

**Supporting:**

- Pirolli & Card's notional model has a foraging loop and a sensemaking loop, including the steps "Search for support" and "Reevaluate: Are we sure?" [S15 Fig. 2, §2.2; INS]. It reports **preliminary** cognitive task analysis results, not a validated design.
- The data/frame model treats sensemaking as fitting data into a frame, questioning it and reframing [S17; S18; DOIs verified; not inspected].
- Heuer's ACH focuses on disconfirming evidence and diagnosticity [S19].
- Confirmation bias is pervasive in the laboratory [S24; DOI verified; not inspected].

**Contrary:** P-1. Structure did not improve outcomes, and expert analysts may show less bias than the laboratory literature suggests [S23 Study 2; INS].

**Challenging the analyst without a confirmation loop [PRO, R02]:**

1. Every system-generated statement is a record with origin SYSTEM. It never counts as an independent source for a claim the system derived itself.
2. Re-ingesting the system's own summary is a **circular citation** (the case A defect class), and is flagged as one.
3. The challenge targets the *preferred* explanation's weakest premise, and shows the evidence against it (case C: e6, e7).
4. The challenge is scheduled, not repeated. It is offered once per material change, in the same way as notices.

Self-reinforcement is the analyst-side twin of `Reasoner.origins` counting a cycle as two origins [S69; INS; case A].

### Q6 · Action

**Supporting:**

- Information value theory [S41; DOI verified] and the decision-theoretic account of value of information [S42 §4.1; INS] support case C's expected-loss, EVSI and net-value computation. Two methods agree, and a sensitivity case flips the decision.
- When probabilities are indefensible, imprecise-probability rules (E-admissibility) or minimax regret apply [S09 §3.3; INS; case C §C4].

**Contrary:**

- *Dilation*: learning can **widen** imprecise estimates [S09 §3.1; INS], so "measure first" is not always informative.
- Raw analyst probabilities may need post-processing before use: in one laboratory task, coherentizing them reduced error [S20 p. 616]. Whether that holds for real outcomes was not tested.
- Decision rules that ignore likelihood can favour an action that loses in most states (case C: minimax loss chooses *defer*).

**Literary analogue [R02].** The "action" is choosing which question to ask the author. The cost is the author's time and attention. No defensible losses exist, so the defensible rule is **ordinal**: at most three questions, ranked by how much the reading would change, with one withheld (see [04](04-Reader-and-Analyst.md)).

### Q7 · Transfer

**What survives a domain change [R02, case D]:**

- immutable records;
- the four time axes;
- revision acts;
- flagged dependent conclusions;
- interpretation sets;
- erasure.

**What breaks:**

- quantitative claims;
- process dependencies (shared code or instruments);
- defeasible lineage;
- robustness vs replication.

**Where literary conventions become dangerous [R02]:**

| Literary convention | Danger in analysis |
|---|---|
| The author's word is constitutive of story fact | Turns an expert's or senior author's word into a finding (case D: T1) |
| Deliberate ambiguity is a valued outcome | ICD 203 requires uncertainty to be *expressed*, not left vague [S16 D.6.e(2)] |
| "We've debated enough" closes a topic | In analysis, closure is a decision to stop, never a finding (T-7) |
| An unreliable narrator's errors may be designed | An analyst would read a source's errors as intended signals |
| Withholding to create suspense | Withholding from a decision-maker |

**What a source's authority entitles it to settle [R02]:**

- An author settles *what is true in their story*, within the text they publish.
- A witness settles *what they say they saw*, not what happened.
- A standards body settles *what conformance means*.
- On empirical questions, the literature on authoritative testimony is split. *Preemptive* accounts let an authority's word replace the hearer's own reasons; *non-preemptive* accounts add it to them [S49 §5; INS]. R02 adopts the non-preemptive reading for every source except the author on story facts. **This is a design choice, not a settled result.**
- Nobody settles an empirical claim by authority [S54; INS]. A replication is "a study for which any outcome would be considered diagnostic evidence about a claim from prior research", which makes replication theory-dependent.

## 3 · Seven areas, organised by design choice

Each row names at least two primary works. "Choice" is the design decision the literature informs.

| Area | Choice it informs | Primary works (and how they were accessed) | Position taken [R02] |
|---|---|---|---|
| Computational epistemology | What guarantees may be claimed | Gold 1967 [S02]; Fagin, Halpern, Moses & Vardi 1995 [S59]; Halpern & Moses 1992 [S08]. Via the SEP entries [S01; S07], inspected | Claim no convergence or completeness. Bounded per-holder records, not a general epistemic logic. |
| Sensemaking | Whether to impose a workflow | Pirolli & Card 2005 [S15, INS]; Klein, Moon & Hoffman 2006 [S17; S18]; Heuer 1999 [S19]; ACH studies [S20–S23, INS] | Support foraging (lineage, retrieval) and an explicit challenge step. Do **not** impose an ACH matrix. |
| Knowledge and time | How to represent when things happened and became known | Allen 1983 [S32]; Dechter, Meiri & Pearl 1991 [S33]; van Ditmarsch, van der Hoek & Kooi 2008 [S60]; DEL [S06, INS] | Four time axes. A bounded simple temporal network, which 0.2.0 already has (`TemporalNetwork`, with bounded disjunctions). |
| Revision and disagreement | How to keep conflicts and withdrawals | AGM 1985 [S04]; Darwiche & Pearl 1997 [S05]; Doyle 1979 [S13]; de Kleer 1986 [S14]; Belnap 1977 [S12]; Dung 1995 [S34]; Modgil & Prakken 2014 [S35]. Via SEP [S03; S11; S38], inspected | A belief base with justifications. Contexts for incompatible branches. No global consistency enforcement. |
| Uncertainty and decision | When to compute and when to rank | Howard 1966 [S41]; Brier 1950 [S43]; Gneiting & Raftery 2007 [S44]; Clemen & Winkler 1985 [S31]; Mandel et al. 2018 [S20, INS]; Friedman et al. 2018 [S45] | Compute only in the analyst domain, with stated inputs. Never on interpretations. |
| Provenance and meaning | What to exchange | PROV-DM [S25, INS]; Moreau et al. 2011 [S26]; Groth et al. 2010 [S27]; Chesñevar et al. 2006 (AIF) [S36, abstract INS]; Dong et al. 2009 [S29, INS] | Lineage is exportable (PROV). Claims and arguments are not, without loss (§4). |
| Interpretation | Whether to score readings | Iser 1972 [S51]; Plank 2022 [S52, INS]; Aroyo & Welty 2015 [S53]; hermeneutics [S50, INS] | Preserve plural readings. Evaluate defensibility and preservation, not truth. |

**Claim equivalence**, a cross-cutting dependency:

- Textual entailment was posed as a benchmark task [S57].
- Crowd-built inference data contain annotation artefacts: a hypothesis-only classifier labels about 67% of SNLI and 53% of MultiNLI correctly [S58, abstract; INS].
- Previously checked claims are *retrieved and ranked* (BM25 plus re-ranking), not decided [S56 §§1, 4; INS].

**R02 reading:** paraphrase equivalence is available as **ranked candidates for human confirmation**, not as a decision. That shapes the comparison rule in [02 §5](02-Architecture-Decision.md).

## 4 · Four systems from distinct traditions

Every system was inspected at a pinned commit through the GitHub API and raw files (2026-12-23, 15:39–15:41Z). Nothing was executed.

| | TweetyProject [S65] | ProvToolbox [S66] | pgmpy [S67] | Argdown [S68] |
|---|---|---|---|---|
| Tradition | Formal argumentation and belief dynamics | Provenance (W3C PROV) | Probabilistic graphical models | Argument mapping workbench |
| Commit | `046e57ca…` (2026-10-18) | `87ed9b76…` (2026-12-22) | `2d97196e…` (2026-12-16) | `0dee4c11…` (2026-12-22) |
| Language, size | Java; 3,094 tree entries; 51 top-level modules | Java (plus Scala); 6,120 entries | Python; 1,016 entries | TypeScript; 798 entries |
| Source path examined | `org-tweetyproject-beliefdynamics/…/CredibilityRevision.java` (revision of belief bases ordered by credibility); `org-tweetyproject-arg-aspic/…/AspicArgumentationTheory.java`; 69 Dung reasoner classes; parsers for APX, TGF, ICCMA23 | `modules-core/prov-model/…/WasDerivedFrom.java`; modules prov-model, prov-n, prov-jsonld, prov-jsonld-xml | `pgmpy/inference/ExactInference.py`: `VariableElimination.query(variables, evidence, virtual_evidence, elimination_order)`; readers and writers for BIF, XMLBIF, UAI, NET and XDSL | `packages/argdown-core/src/model/model.ts`: `RelationType` = attack, support, entails, contrary, contradictory, undercut; `IEquivalenceClass` |
| What humans supply | Formalised arguments, rules, preferences or belief bases; a credibility order | Provenance assertions: entities, activities, agents, derivations | Graph structure and every conditional probability | Every statement, argument and relation, written in Argdown syntax |
| What it computes | Extensions (grounded, preferred and others); revised belief bases | Serialisation, conversion and the PROV object model. **No support or truth computation.** | Exact or approximate posteriors | Maps, an inferred relation closure between equivalence classes, exports (JSON, Dot, GraphML, HTML) |
| Can its reasoning be inspected? | Yes in principle: explicit extensions, open code. Explanations of *why* need extra work. | Yes: a declarative graph | Partly: factors are inspectable, explanations are not | Fully: it is the human's own text |
| Lost on interchange with LiteraryNLP-style records | Text anchoring, modality, perspective and provenance, because a claim must become a formula | Claim content, polarity, modality and perspective. PROV records lineage, not meaning. | Where each number came from, and dissent | Probabilities, time and lineage. **Identity is by statement title** ("statements that share the title … are considered to be logically equivalent", `model.ts`): two witnesses who use the same wording under the same title are merged, against the commission's rule. |
| Licence (as it affects adoption) | README and source headers: LGPL-3.0 from v1.6. **`pom.xml` `<licenses>` says GPL-3.0**, and the GitHub API reports GPL-3.0. The conflict must be resolved before any dependency. | MIT-style (`license.txt`; Southampton, KCL, Sussex). GitHub reports NOASSERTION. | MIT | MIT |
| Java interop, local use | Native Java. `pom.xml` targets Java 15 bytecode, which runs on 25. | Native Java | Separate Python process: **breaks the single offline JVM** | None (Node) |
| Maintenance signal | Active (2026-10 commit) | Active (2026-12) | Active (2026-12) | Active (2026-12) |
| Verdict for R02 | Worth a *test oracle* for any future argumentation feature. Not worth a dependency now. | The best candidate for a **lineage export**, if one is ever demanded | Unnecessary at the case scale: the case arithmetic is about 100 lines with exact fractions | A design lesson only: title-based identity is the false merge the comparison rule must avoid |

**Rights.**

- R02 bundles **no** code, data or models from these systems. Only paths and short quoted identifiers appear here.
- **Code.** Licences as tabulated above.
- **Data.** None used.
- **Models.** None used.
- **Documents.** SEP entries are copyright of their authors and SEP. They are cited, not redistributed. JDM and CR:PI articles are CC BY [S20; S21; S23]. ICD 203 is a US Government work [S16]. The Heuer PDF permits non-commercial educational copying [S19, p. iii; INS]. W3C documents are under the W3C document licence [S25; S28].

## 5 · Search log and missing evidence

**Search dates.** All 2026-12-23. 15:34–15:41Z for the main collection, 15:53Z for the open-access NLP papers.

**Methods:**

- Direct retrieval of named SEP entries, W3C Recommendations and open-access PDFs.
- WebSearch, standard mode, with generic queries:
  - "analysis of competing hypotheses accuracy experiment Mandel 2018";
  - "Dong Berti-Equille Srivastava 2009 source dependence pdf";
  - "TweetyProject license";
  - "Whitesmith ACH serial position confirmation bias".
- GitHub REST API (repository metadata, commits, trees).
- doi.org HEAD checks for 49 DOIs (all redirected).
- Crossref metadata for 48 DOIs, plus two Crossref bibliographic searches (Fenton–Neil–Lagnado; Zadeh).

**Versions.** SEP revision dates and W3C Recommendation dates are recorded in [`06-Sources.csv`](06-Sources.csv), as are the commit SHAs.

**Corrections to the commission's starting links:**

- Pirolli & Card: the andymatuschak mirror PDF resolves (6 pp.). There is no DOI; it is a conference paper.
- "Towards an AIF" resolves at DOI 10.1017/S0269888906001044 (KER 21(4), published online 4 Dec 2006).
- The first Heuer URL tried (`…/Pyschology-…`, misspelt) returned 404. The working PDF is `https://www.cia.gov/resources/csi/static/Psychology-of-Intelligence-Analysis.pdf`.
- The Argdown repository moved from `christianvoigt/argdown` to `argdown/argdown`.

**Missing or weak evidence:**

- **Paywalled primary works.** The content of the following was **not inspected**: Gold; AGM; Doyle; de Kleer; Dung; Modgil & Prakken; Klein et al.; Clemen & Winkler; Parasuraman & Manzey; Nickerson; Bikhchandani et al.; Iser; Aroyo & Welty. Claims about them are as reported by SEP, or limited to the title and abstract.
- **Not re-read.** Heuer's ACH chapter was not re-read in R02.
- **Abstract only.** Whitesmith 2019.
- **No studies of these tools in use.** R02 found no controlled study of literary-analysis tools that represent perspective or lineage. No such search succeeded, so *absence is not evidence of absence*.
- **No accessible evaluation for comparison.** No evaluation of argument-mapping or provenance tools for human decision quality was found in accessible form.

## 6 · Overlap and disagreement with LIT-R01

**Independence.** The same session wrote LIT-R01, earlier on 2026-12-23. R02 recorded its provisional findings in its checkpoint at 15:53Z, before reopening the R01 memo. The two works are **not independent**.

| Topic | R01 | R02 | Relation |
|---|---|---|---|
| Ontology breadth | "Overdesigned for now", with no producer from text. Add no types until LIT-003 shows a reader can populate them. | A shared framework would multiply this: case D adds types the literary side never uses | **Agree**, and R02 extends it |
| Revision-aware ledger "with single notices" | Survives | Single notices can hide a *material* change. After a move makes a decision STALE, a later negation emits no notice (inspected `Ledger.java` lines 371–386). | **Partial disagreement**: R02 qualifies R01's praise |
| Within-item moves (R01 D2) | Blocker | Interacts with case B's move test when scenes share an item | Agree; R02 relies on it |
| Origins and relays | Not examined | `Reasoner.origin` counts a citation cycle as two origins | **New in R02** |
| The next experiment | A LIT-003 model reader on the R01 fixtures | The extraction falsifier in [05](05-Evaluation-and-Paper.md). Complementary, and it should run *after* R01's. | Different questions; no conflict |
| Where the weakness lies | The reading from text | The same. Reasoning machinery is not the bottleneck: nothing populates it from text. | **Agree**. This is the strongest shared conclusion, and it is why R02 recommends against extraction now. |
