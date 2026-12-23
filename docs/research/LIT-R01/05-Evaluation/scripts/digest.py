"""Summarise LiteraryNLP CLI outputs for one input book, for scoring by hand (standard library only).

Usage: python3 -I digest.py <raw dir> <book name>   e.g.  results/raw/LNP-020 R01-B
Reads only the saved outputs; does not run anything.
"""
import json
import pathlib
import sys

d = pathlib.Path(sys.argv[1])
n = sys.argv[2]


def load(cmd):
    p = d / f"{n}.{cmd}.out"
    return p.read_text(encoding="utf-8") if p.exists() else ""


an = load("analyze")
if an.strip():
    a = json.loads(an)
    c = a["cast"]
    labels = {e["id"]: e["label"] for e in c["entities"]}
    print("ENTITIES:", "; ".join(f"{e['label']}[{e.get('kind')},{e.get('gender')}]" for e in c["entities"]))
    for m in c["mentions"]:
        if m["type"] in ("PROPER", "NOMINAL") or m["type"] == "PRONOUN":
            l = m["link"]
            tgt = labels.get(l.get("entity"), "") if l.get("entity") else ",".join(labels.get(x["entity"], x["entity"]) for x in l.get("candidates", []))
            print(f"  MENTION {m['paragraph']} '{m['text']}' {m['type']} -> {l['status']} {tgt} ({l.get('basis')})")
    for p in c.get("identityProposals", []):
        print("  IDENTITY", json.dumps(p, ensure_ascii=False)[:400])
    for q in c.get("quotes", []):
        print("  QUOTE", q.get("paragraph", ""), repr(q.get("text", ""))[:60], "->", json.dumps(q.get("attribution", q.get("speaker")), ensure_ascii=False)[:200])
    for ev in a.get("events", []):
        print(f"  EVENT {ev['trigger']['paragraphId']} '{ev['trigger']['text']}' pred={ev.get('predicate')} pol={ev.get('polarity')} stance={ev.get('stance')} src={ev.get('source')} agent={labels.get(ev.get('agent'), ev.get('agent'))}")
    for r in a.get("relationships", []):
        print("  REL", json.dumps(r, ensure_ascii=False)[:250])
    for t in a.get("times", []):
        print("  TIME", t.get("text") or json.dumps(t, ensure_ascii=False)[:150])
fr = load("first-reading")
for i, line in enumerate([x for x in fr.splitlines() if x.strip()], 1):
    j = json.loads(line)["content"]
    print(f"JOURNAL K{i} chapter={j['chapterId']} cast=" + "; ".join(f"{e['label']}[{e.get('gender')}]" for e in j.get("cast", [])))
    for q in j.get("identityQuestions", []):
        print("   IDQ", json.dumps(q, ensure_ascii=False)[:300])
    for s in j.get("speakers", []):
        print("   SPK", json.dumps(s, ensure_ascii=False)[:250])
    for s in j.get("statements", []):
        print(f"   STMT {s.get('stance')} {s.get('source')} {s.get('polarity')} '{s.get('text')}'")
    for k in j:
        if k not in ("documentId", "chapters", "chapterId", "prefixRevision", "cast", "names", "speakers", "identityQuestions", "statements", "statistics"):
            print("   OTHER", k, json.dumps(j[k], ensure_ascii=False)[:300])
for cmd in ("check", "retrospective", "questions"):
    t = load(cmd).strip()
    print(f"{cmd.upper()}:", (t[:1500] if t else "(empty)"))
