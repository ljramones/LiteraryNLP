# Transfer change log · case D against shared concepts v1

The baseline is [`01-Shared-Concepts-v1.md`](01-Shared-Concepts-v1.md), sha256 `bf08a1d1…80213`, frozen 2026-12-23 15:51Z.

Nothing below has been applied to v1. Each entry records what the replication domain required, and how a repair would cost the literary consumer.

| ID | Kind | Frozen concept affected | What the replication case needed | Consequence if added to a shared core | Literary need? |
|---|---|---|---|---|---|
| T-1 | **new type** | SC-02 lineage edge | A lineage edge that is itself a *claim*, with a source, a status and an uncertainty (a re-released dataset under a new identifier) | Lineage becomes defeasible. Every family count then depends on a lineage-discovery step, so the A4 "range across scenarios" output becomes the normal case, not the exception. | **Yes, latent.** Two manuscript passages copied from one research note is the same pattern. 0.2.0 treats `parentAttribution` as given. |
| T-2 | **new type** | SC-04 claim | A quantitative claim: magnitude, interval and units. "d = 0.10 [−0.05, 0.25]" is neither a confirmation nor a negation. | The comparison rule needs interval logic (overlap, equivalence margins). Polarity is no longer the conflict test. | **No.** Nothing in B needed it. Adding it would put unused machinery into LiteraryNLP. |
| T-3 | **exception** | SC-05 comparison | Whether DIFFERS(scope) still bears on the original claim depends on a *domain theory* of relevant differences (Nosek & Errington 2020: a replication is a study whose outcome would count as evidence about the prior claim) | The shared core cannot decide it, and must return UNRESOLVED with the differences listed | **Analogous.** Whether a scene with a changed setting "repeats" an earlier one is also a matter of interpretation |
| T-4 | **new type** | SC-07 source family | A *shared process* (code, protocol, instrument operator) as a dependency distinct from a shared origin. P1 and P3 share exclusion code but not data. | Families become multi-dimensional: data, process, personnel. A single family count is no longer well defined. | **Weak.** A shared research source behind two characters' speeches is the closest analogue, and SC-07 already covers it as an origin. |
| T-5 | **lost distinction** | SC-07 | Robustness (same data, other analysis) vs replication (new data, same protocol) vs generalisation (new data, other protocol) | Needs T-4's dimensions plus T-3's theory | **No** |
| T-6 | **domain assumption** | (not shared: authority) | No holder's authority settles an empirical question, so T1 is testimony | Confirms the v1 decision to keep "the author decides" out of the shared core. **The literary convention is dangerous here.** | **Opposite.** The author's decision is constitutive of story facts, within the published text |
| T-7 | **domain assumption** | SC-13 closure | Closing a debate is a decision to stop, never a finding, unlike an author's closure of a story question | SC-13 must not carry any truth effect. In v1 it does not, but LiteraryNLP's author decision can be constitutive. | **Differs** (see T-6) |

## Summary

**Count.** Seven entries: three new types (T-1, T-2, T-4), one exception (T-3), one lost distinction (T-5) and two domain assumptions (T-6, T-7). Four of the seven matter only for the replication domain (T-2, T-4, T-5 and T-6 inverted).

**What survived unchanged:**

- records;
- times and revision;
- dependent-conclusion flagging;
- interpretation sets;
- erasure.

Perspective status (SC-09) was simply unused.

**Reading** (derived in R02; one invented case, so not generalisable):

- The concepts that transferred are those LiteraryNLP 0.2.0 *already* implements in its own packages: revision, journal, ledger and times.
- The concepts that broke are those a second domain would *add*.
- **A shared core designed today would either omit what the second domain needs, or carry machinery the literary product never uses.** That is an argument for waiting until a real second consumer exists (see `../02-Architecture-Decision.md`).
