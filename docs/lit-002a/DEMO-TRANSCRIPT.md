# 0.2.0 demo transcript

Output of `java -jar literarynlp-core/target/literarynlp-0.2.0.jar demo` at the release candidate (JDK 25, offline, on a
disposable store). The same transcript is produced under the network-denial profile of `scripts/consumer-check.sh`. The
reading is a recording and the author inputs are scripted, as its second line says.

```text
LiteraryNLP 0.2.0 · LIT-002 acceptance scenario
Invented source (02 §3); a RECORDED reading (workflow proof only); author inputs are SCRIPTED.

Step 1 · Open a disposable source with a visible unwritten gap and an excluded note
        manifest items 5; visible 3 prose items, 1 gap(s) [UNWRITTEN]; coverage complete=true
  ok    three written chapters are visible and the unwritten chapter is a content-free gap
  ok    coverage is complete for the written text
  ok    no note contents, gap title or gap synopsis in the projection, export or any reader channel

Step 2 · Offer a whole-work import at an earlier cutoff
        admission: Refused[status=OUT_OF_SCOPE, reason=import was generated for another projection]
  ok    an import made from the whole work is rejected for the prefix
  ok    the prefix reading is byte-identical under a changed ending (10 channels)

Step 3 · Run Core alone
        evidence: 3 chapter journals, 5 characters, 12 cited mentions (12 verified on the exact source bytes), 0 evidence questions (none is required: nothing here is ambiguous to the rules)
  ok    deterministic evidence is available: a journal per visible chapter, an evidence report, and every citation verifies on the exact bytes
        interview gate: Refused[status=PROVIDER_UNAVAILABLE, reason=NO_READER: no literary reader has read this work]
  ok    the literary reading is unavailable, so interpretive questions are refused
        direct correction preview: Orr / Kel are different people; 1 change(s), 12 unchanged readings
  ok    a direct correction is permitted without a literary reading

Step 4 · Load a controlled recorded reading and seal it; restart before delivery
        sealed asb79f82d7a074e186e969 reader literarynlp.recorded-fixture-reader (RECORDED), 11 entries, seal b79f82d7a074e186
  ok    after a restart the interview is still blocked: sealed is not delivered

Step 5 · Deliver and acknowledge the matching assessment; restart
        prompt q1: When Kel says ‘I saw it’, should a reader be able to identify the event here?
          - Yes, Kel means the cutting of the rope (‘it’ names the cutting; that Kel saw it stays Kel’s own claim)
          - Yes, Kel means another event (the line names another event; say which)
          - No, it should stay open (which event Kel means stays deliberately open)
          (the author may also answer in their own words, or leave it undecided)
  ok    exactly one eligible prompt appears, from the recorded workflow
  ok    the options answer only which event ‘it’ names; none makes Kel a witness or a liar
        preview on a copy, choosing the first option: adopted cutting, concerns UNCLASSIFIED, 1 new entry
  ok    choosing the cutting records the referent only: no sighting, witness or world fact is derived

Step 6 · Give an unclassified reply, then explicitly close the issue
        recorded words: "Kel saw the severed rope later. I want the first reading to suggest a lie."; adopted alternative: null; echo (unconfirmed): open; discussion CLOSED
  ok    the exact reply is kept, no canon is inferred from the echo, and the issue is closed
  ok    the reply's two clauses stay one unclassified answer; neither becomes an approved fact

Step 7 · Move the cited clue and negate its assertion
        after the move: evidence MOVED, applicability APPLIED, discussion CLOSED, notices 0
        after the negation: evidence EDITED, applicability STALE, discussion CLOSED, reasons [the premise was negated or un-negated]
  ok    the revision is a new reading branch; the old assessment does not apply to it
  ok    closure is preserved through both revisions
  ok    one notice for the one meaningful transition (negation), none for the move, none duplicated by a retry
  ok    the earlier branch reproduces unchanged

Step 8 · Retry the same committed action against its original head
        retry: complete, replayed true, sequence 1, the original correction's entry true
  ok    the same receipt is returned and nothing is duplicated
        conflicting content: Refused[status=CONFLICT, reason=the retry key was already used for different content]
  ok    conflicting content under the same retry key is refused

Step 9 · On independent copies: archive, revoke, marked purge and marker-free rebuild
        archive: 7 entries, answer ACTIVE (archived), reply text present, correction ACTIVE
  ok    archive: the unaffected decision is intact
  ok    archive preserves the answer and marks it archived
        revoke: 7 entries, answer REVOKED, reply text present, correction ACTIVE
  ok    revoke: the unaffected decision is intact
  ok    revoke withdraws the answer and keeps its history
        marked-purge: 6 entries, answer absent, reply text absent from every managed file, correction ACTIVE
  ok    marked-purge: the unaffected decision is intact
  ok    a marked purge keeps only a content-free marker
        erase: 4 entries, answer absent, reply text absent from every managed file, correction ACTIVE
  ok    erase: the unaffected decision is intact
  ok    a marker-free erasure leaves no marker and no trace of the text in managed files
  ok    the four outcomes are observably different


  ok    the author's source files are byte-identical after every step
PASSED 30/30 observations
disposable directory removed
```
