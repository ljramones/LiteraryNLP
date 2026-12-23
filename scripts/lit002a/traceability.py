#!/usr/bin/env python3
"""Reconciles the requirements traceability matrix (07) for the 0.2.0 release (CLAUDE-LIT-002A).

    python3 -I scripts/lit002a/traceability.py <07-Requirements-Traceability.csv> [out.csv]

Reuses scripts/traceability.py (the LIT-002 mapping, unchanged; its dated output stays in
docs/lit-002/TRACEABILITY.csv) and applies the LIT-002A changes listed in CHANGES below:
- API-01 closes on passing round trips (F1);
- K5 gains within-item move evidence (LIT-R01 D2);
- CLM-05 is widened and partly delivered (F3, LIT-R01 D3);
- INT-06 records the reworded-aspect limitation (LIT-R01 R11-O6);
- named partial rows are carried to the increments the commission assigns.

Status rules are the LIT-002 ones: Passed only when every named test ran and passed (a skip is not a pass),
Partial or Deferred never upgraded by passing tests. The extra column "Carried to" names the increment
that owns the remainder of a Partial row.
"""
import csv
import importlib.util
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))
spec = importlib.util.spec_from_file_location("lit002_traceability", os.path.join(ROOT, "scripts", "traceability.py"))
base = importlib.util.module_from_spec(spec)
spec.loader.exec_module(base)

EV = "docs/lit-002a/EVIDENCE.md"
COMMANDS = dict(base.COMMANDS)
COMMANDS.update({
    "demo": ("java -jar literarynlp-core/target/literarynlp-0.2.0.jar demo", "Passed", EV + "#demo"),
    "consumers": ("scripts/consumer-check.sh", "Passed", EV + "#consumers"),
    "network": ("scripts/consumer-check.sh (network denial with positive control)", "Passed", EV + "#network-denial"),
    "perf": ("scripts/lit002a/perf-campaign.sh", "Passed", "docs/lit-002a/PERFORMANCE.md"),
    "privacy": ("scripts/privacy-audit.sh v0.1.0 HEAD", "Passed", EV + "#privacy"),
    "build": ("mvn -o clean verify -Pburrtoken,onnx,eval (isolated repository)", "Passed", EV + "#final-build"),
    "docs": ("docs/lit-002a/RELEASE-GUIDE.md, CORRECTIONS.md, docs/lit-002/SCHEMAS.md", "Passed", "review"),
})

M = dict(base.M)
CARRIED = {}


def change(rid, tests=None, cmds=None, fixed="keep", evidence=None, carried=None):
    t, c, f, e = M[rid]
    M[rid] = (tests if tests is not None else t, cmds if cmds is not None else c,
              f if fixed == "keep" else fixed, evidence if evidence is not None else e)
    if carried:
        CARRIED[rid] = carried


# ------------------------------------------------------------------------------------------- CHANGES
change("API-01",
       tests=M["API-01"][0] + ["ManifestExtensionsTest", "ManifestCliTest"],
       cmds=["docs", "consumers"], fixed=None,
       evidence="Versioned schemas, canonical JSON Lines, stable wire names, bounded inputs, golden fixtures, typed IDs, "
                "fail-closed critical extensions, migration tool and compatibility tests. Optional extensions are kept "
                "on round trip with their JSON types in source manifests (root and item) as well as journal records: "
                "library, CLI and external consumer (consumer-v2), with a versioned manifest.v2 digest and a verified "
                "migration receipt for RC digests (F1).")
change("K5", tests=["AlignmentTest", "WithinItemMoveTest"],
       evidence="All eight alignment results with proof and lineage. Moves within an item as well as across items "
                "(LIT-R01 D2, R11-O3), with duplicate-text, ambiguous, negation and changed-context controls; the "
                "LIT-002 evidence showed MOVED across items only.")
change("CLM-05",
       tests=M["CLM-05"][0] + ["HonorificPolicyTest", "R01GenderAcceptanceTest"], fixed="Partial",
       evidence="Rules analyzer and evaluation: names, spellings, honorifics, occupational and status labels, kinship "
                "and animal nouns assign no gender; the only evidence is cited pronoun agreement; no name-gender "
                "dictionary, score or tie-breaker; policy-aware evaluation beside the frozen one (F3; LIT-R01 D3, "
                "X2-DQ, R04-X2, X3-X1). Remaining: separate storage of self-description, another person's assertion "
                "and author declaration, and learned components.",
       carried="LIT-003")
change("INT-06",
       tests=M["INT-06"][0] + ["WithinItemMoveTest#knownLimitationForLit003ARewordedAspectOpensANewTopic",
                               "WithinItemMoveTest#r11TheDecisionSurvivesAnIntactMoveAndGoesStaleOnlyWhenNegated"],
       evidence="Closure by canonical topic across aliases, restarts, revisions (including moves within an item) and a "
                "new reader; quarantine; one notice. Closure holds only for a structurally identical topic aspect: a "
                "reworded aspect opens a new topic (LIT-R01 R11-O6). Paraphrase closure and the coaching filter: LIT-003.",
       carried="LIT-003")
change("CLM-04", carried="LIT-003")
change("QA-01", cmds=["perf"], carried="LIT-003")
change("K4", carried="LIT-003")
change("H9", carried="LIT-004")
change("B-05", carried="LIT-008")


def main():
    src = sys.argv[1]
    out = sys.argv[2] if len(sys.argv) > 2 else os.path.join(ROOT, "docs", "lit-002a", "TRACEABILITY.csv")
    with open(src, encoding="utf-8-sig", newline="") as fh:
        rows = list(csv.DictReader(fh))
    # .work/compat-consumer is the compatibility probe of scripts/consumer-check.sh: the unmodified 0.1.0
    # consumer sources run against 0.2.0, and exactly one test fails, by design, for the documented F3 change.
    # consumer-check.sh enforces that exact result, so the probe's report is not a suite outcome here.
    real_glob = base.glob.glob
    base.glob.glob = lambda pat: [f for f in real_glob(pat) if os.sep + "compat-consumer" + os.sep not in f]
    try:
        res = base.outcomes()
    finally:
        base.glob.glob = real_glob
    counts = {}
    with open(out, "w", encoding="utf-8", newline="") as fh:
        w = csv.writer(fh, lineterminator="\n")
        w.writerow(["ID", "Type", "First milestone", "Suite", "Status", "Test or command", "Evidence or exception",
                    "Carried to"])
        for r in rows:
            rid, ms = r["ID"], r["First milestone"]
            if rid in M:
                tests, cmds, fixed, ev = M[rid]
                st, n = base.status_of(tests, res) if tests else ("Passed", 0)
                for c in cmds:
                    cst = COMMANDS[c][1]
                    if cst != "Passed" and st == "Passed":
                        st = cst
                if fixed and st == "Passed":
                    st = fixed
                elif fixed and st != "Passed":
                    st = st + " (" + fixed + ")"
                refs = ["*all suites*" if t == "*" else t for t in tests] + [COMMANDS[c][0] for c in cmds]
                evid = ev
                if n:
                    evid = (evid + " " if evid else "") + f"[{n} test cases]"
                for c in cmds:
                    evid += f" [{COMMANDS[c][2]}]"
                carried = CARRIED.get(rid, "")
                if st.startswith("Partial") and not carried:
                    carried = "UNASSIGNED"
                w.writerow([rid, r["Type"], ms, r["Suite"], st, "; ".join(refs), evid.strip(), carried])
            elif ms != "LIT-002":
                st = "Deferred to " + ms
                w.writerow([rid, r["Type"], ms, r["Suite"], st, "", "Planned for " + ms + "; not part of 0.2.0.", ms])
            else:
                st = "Unmapped"
                w.writerow([rid, r["Type"], ms, r["Suite"], st, "", "NO MAPPING", ""])
            key = "Deferred" if st.startswith("Deferred") else st.split(" (")[0]
            counts[key] = counts.get(key, 0) + 1
    print(out)
    print(", ".join(f"{k} {v}" for k, v in sorted(counts.items())), f"(total {len(rows)})")
    for rid in sorted(CARRIED):
        print(f"  {rid} carried to {CARRIED[rid]}")


if __name__ == "__main__":
    main()
