# LIT-002 evidence

The command outputs behind the claims in `TRACEABILITY.csv`. Each section names the command, where it
ran and what it showed. Raw logs, profiles and generated stores stay in the ignored `.work/` directory
and are not committed.

## Demo

`java -jar literarynlp-core/target/literarynlp-0.2.0.jar demo`. Exit 0, 27 of 27 observations. The same
transcript was produced inside the consumer check from the jar installed in the isolated repository, and
again under network denial. Entry IDs and seals below come from the fixed invented inputs; store IDs
differ per run.

```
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
        sealed as49326bf475715af73e6f reader literarynlp.recorded-fixture-reader (RECORDED), 11 entries, seal 49326bf475715af7
  ok    after a restart the interview is still blocked: sealed is not delivered

Step 5 · Deliver and acknowledge the matching assessment; restart
        prompt q1: When Kel says ‘I saw it’, should a reader be able to identify the event here?
          - Yes: the cutting of the rope (Kel becomes a second witness)
          - Yes: something else (the line names another event; say which)
          - No: it should stay open (the line stays deliberately open)
  ok    exactly one eligible prompt appears, from the recorded workflow

Step 6 · Give an unclassified reply, then explicitly close the issue
        recorded words: "Kel saw the severed rope later. I want the first reading to suggest a lie."; adopted alternative: null; echo (unconfirmed): open; discussion CLOSED
  ok    the exact reply is kept, no canon is inferred from the echo, and the issue is closed

Step 7 · Move the cited clue and negate its assertion
        after the move: evidence MOVED, applicability APPLIED, discussion CLOSED, notices 0
        after the negation: evidence EDITED, applicability STALE, discussion CLOSED, reasons [the premise was negated or un-negated]
  ok    the revision is a new reading branch; the old assessment does not apply to it
  ok    closure is preserved through both revisions
  ok    one notice for the one meaningful transition (negation), none for the move, none duplicated by a retry
  ok    the earlier branch reproduces unchanged

Step 8 · Retry the same committed action against its original head
        retry: Complete[result=Commit[receipt=Receipt[entryId=j2fc2d9c1fd991d075fd9, generation=1, sequence=1, record=bfcd8a2e5a122782ba63a62f54e94048c28b035cf1159a3abbf718e8eb9d82e8, purged=false], replayed=true]]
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
PASSED 27/27 observations
disposable directory removed
```

## Consumers

`scripts/consumer-check.sh` (exit 0). Offline Maven with an isolated repository `.work/consumer-repo`;
`~/.m2` is a read-only tail and is never written.

| Check | Result |
| --- | --- |
| Clean install of the core into the isolated repository; the built jar equals the installed jar | passed; 224 core tests ran, 0 failures |
| `examples/consumer` (pinned to 0.1.0) against the **released** 0.1.0 jar (sha256 `c55ab29a9cca4cc7…`, verified from Surefire's class path) | 4 tests, passed |
| Unmodified 0.1.0 consumer sources against 0.2.0 (source and behaviour compatibility) | 4 tests, passed |
| `examples/consumer-v2`, a separately built named module: golden Unicode bytes, canonical JSON vectors, exports and requires (`java.base`, `java.management` only), schema fixtures, recovery after a torn tail, source privacy canaries, the CLI demo through `Main.run` | 7 tests, passed |
| The v2 session on the module path (`java --module-path … -m com.example.novelist.v2/…Session`) | passed |
| The packaged CLI demo from the installed jar | 27/27 |

Incompatibilities found: none. See `MIGRATION-AND-RECOVERY.md` for the additive changes.

## Network denial

The method is macOS `sandbox-exec` with the profile `(version 1)(allow default)(deny network*)`, run
from `scripts/consumer-check.sh`.

| Check | Result |
| --- | --- |
| Positive control: binding a socket to 127.0.0.1 inside the profile fails | refused, so the profile really blocks networking |
| Packaged CLI demo under the profile | 27/27 observations |
| Named-module session under the profile | passed |
| consumer-v2 test suite (Maven offline) under the profile | 7 tests, passed |

`sandbox-exec` is deprecated by Apple but still works on this macOS version. Not observing network
use does not prove that no code path could reach the network. The core also contains no network code:
the core module requires only `java.base` and `java.management`.

## Privacy

`scripts/privacy-audit.sh v0.1.0 HEAD` inspects every blob added or changed by every commit in the range
(not only the final tree), commit messages, and the packaged jars. It looks for:

- the local home path, login name and personal e-mail, taken from the environment at run time;
- credential patterns;
- private locations (manuscript, workfile, session and temporary directories);
- binary or generated artifact types (profiles, heap dumps, logs, models, archives);
- blobs over 2 MB.

Positive control: in a scratch repository, a planted home path, an API-key-shaped string and a `.jfr`
file were all reported.

Run at the step-6 commit, before the documentation commit: 16 commits, 180 added or changed blobs and 8
jars, **no findings**. The audit is repeated on the exact handoff commit, and its result is given in the
handoff report.

## Final build

`mvn -o clean install -Pburrtoken,onnx,eval` with an isolated local repository. Results:

| Module | Tests | Failures | Skipped |
| --- | ---: | ---: | ---: |
| core | 224 | 0 | 0 |
| BurrToken | 69 | 0 | 0 |
| eval | 15 | 0 | 0 |
| ONNX | 16 | 0 | 8 |

The 8 ONNX tests are skipped on purpose: the model directory is empty because the commission forbids
model inference. This matches the baseline. The installed 0.1.0 artifacts in `~/.m2` were not written
(the jar is still `c55ab29a…`).

The one-line demonstration command in `docs/DEMO.md` was run in a fresh shell (`env -i HOME PATH zsh -f`).
It exited 0 and wrote nothing to `~/.m2`. The clean build of the exact handoff commit, from an exported
copy of the commit, is reported in the handoff report.
