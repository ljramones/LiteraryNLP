# Example: mapping LiteraryNLP evidence to Tomoe occurrence-level reviews

**Status: an untested example.** Nothing here has been run against TheTomoeProject, and Tomoe was not
changed. The Tomoe field names come from reading its code and documentation at git `5957ff4`
(clean working tree): `ENTITY-RESOLUTION.md` (the `graph search`, `graph anchor` and
`graph decision` requests), `src/main/java/tomoe/archive/FocusStudy.java`
(`record Anchor(String rev, String occurrence, int paragraph, int offset, String wording)`) and
`src/main/java/tomoe/archive/VisualBook.java`
(`record Citation(universe, snapshot, occurrence, ref, project, branch, role, title, location, labels, quote)`).
No Tomoe manuscript, workfile or report was opened.

## 1. Building a LiteraryNLP book from a Tomoe occurrence

Tomoe cites a paragraph as `REVISION:pN` within one *occurrence* (one copy of a source document) and
gives positions as UTF-16 character offsets. LiteraryNLP paragraph ids accept `:`, so the simplest
mapping keeps Tomoe's reference as the paragraph id:

| LiteraryNLP | Value from Tomoe | Note |
|---|---|---|
| `Book.documentId` | the occurrence handle, made id-safe | one book per occurrence, so copies stay separate |
| `Chapter.id` | the chapter or file within the occurrence | Tomoe's own ordering |
| `Paragraph.id` | `REVISION:pN` exactly | `REVISION` is Tomoe's revision id; `N` its paragraph number |
| `Paragraph.text` | the paragraph's raw text, unaltered | LiteraryNLP stores and digests it byte for byte |

The book's `revision()` digest then changes whenever any paragraph of the occurrence changes, and every
LiteraryNLP citation carries the sha256 of its own paragraph, so a later Tomoe revision makes exactly the
affected citations and decisions `STALE`.

## 2. Citation fields

A LiteraryNLP `Citation` for the name "Mr. Hale" in the dev story looks like this
(from `literarynlp cite fixtures/dev/lantern-ferry.book.json --text "Mr. Hale" --in ch3.p3`):

```json
{"documentId": "dev-lantern-ferry", "chapterId": "ch3", "paragraphId": "ch3.p3",
 "paragraphDigest": "sha256:…", "utf16": [1, 9], "codePoints": [1, 9], "utf8": [3, 11], "text": "Mr. Hale"}
```

| Tomoe field | From the LiteraryNLP citation |
|---|---|
| `ref` (`graph anchor`, `graph show`) | `paragraphId` (when built as in section 1) |
| `offset` (UTF-16) | `utf16[0]`. Tomoe and LiteraryNLP both count UTF-16 units; `codePoints` and `utf8` are there for tools that do not |
| `text` / `wording` | `text`, the exact slice; Tomoe rejects fabricated wording, and so does `Citations.verify` |
| `occurrence` | the book's `documentId` mapped back to the occurrence handle |
| `rev` / `paragraph` (FocusStudy `Anchor`) | the `REVISION` and `N` parts of `paragraphId` |
| `quote` (VisualBook `Citation`) | the paragraph text, or `text` for the span alone |

## 3. Occurrence-level review records

LiteraryNLP findings, questions and decisions all carry lists of `Evidence` (rule, note, citation). A
Tomoe occurrence-level review needs one row per cited occurrence, so each piece of evidence becomes one
anchor request and the LiteraryNLP item becomes the review that groups them:

```json
// LiteraryNLP question Q:mention:m:ch3.p3:1-9  ("Who is 'Mr. Hale'? Tomas Hale or Arthur Hale?")
// -> one anchor per cited passage, then the author's decision
{"tool": "graph anchor", "request": {"ref": "ch3.p3", "text": "Mr. Hale", "kind": "person", "offset": 1}}
{"tool": "graph anchor", "request": {"ref": "ch1.p7", "text": "Arthur Hale", "kind": "person", "offset": 18}}
{"tool": "graph anchor", "request": {"ref": "ch1.p6", "text": "Tomas", "kind": "person", "offset": 89}}
```

| LiteraryNLP | Tomoe meaning |
|---|---|
| `MentionLink` `AMBIGUOUS` with candidates | a registered mention with no confirmed identity; do not create a link |
| `IdentityProposal` (always `PROPOSED`) | a candidate for `graph decision`, never a confirmed link |
| `Decision` `CONFIRM` / `CORRECT` | the author's `graph decision`, citing the same anchors |
| `Decision` `DELIBERATELY_AMBIGUOUS` | an author decision to keep the identity open |
| `Decision` `DEFER` | no Tomoe change; the question stays open |
| `DecisionLog.Status.STALE` | the cited paragraph changed in a later Tomoe revision; ask again |
| `Reinterpretation` (cause `TEXT`) | a disclosure inside the text; keep apart from author knowledge |
| `Journal` (first reading) | what a reader could know at a chapter boundary; never fed author decisions |

## 4. What this example does not claim

- It has not been executed against Tomoe's MCP tools or database.
- Tomoe's decision vocabulary beyond `{"action": "create", "a": "MENTION"}` was not checked, so the
  decision rows above say what to record, not the exact request.
- The `REVISION:pN` numbering, and whether Tomoe counts empty paragraphs, must be confirmed in Tomoe;
  LiteraryNLP keeps empty paragraphs as paragraphs with their own ids.
