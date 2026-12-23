"""Convert frozen LIT-R01 fixtures to literarynlp.book.v1 inputs (standard library only).

Usage: python3 -I make_inputs.py <05-Evaluation dir> <output dir>

This changes only the container. Paragraph ids and texts are copied byte for byte from the fixtures.
Labels (expected/EXPECTED.csv) are never read. Hidden material (synopses, notes, reactions) is never
written into a book file. It goes into separate side files that only the manifest harness reads, and
those runs exist to show the material is excluded.
"""
import json
import pathlib
import sys

root = pathlib.Path(sys.argv[1])
out = pathlib.Path(sys.argv[2])
out.mkdir(parents=True, exist_ok=True)
index = []


def book(doc_id, chapters):
    return {"schema": "literarynlp.book.v1", "documentId": doc_id, "title": doc_id,
            "chapters": [{"id": c["id"], "title": "", "paragraphs": [{"id": p["id"], "text": p["text"]} for p in c["paragraphs"]]}
                         for c in chapters]}


def write(name, obj):
    p = out / name
    p.write_text(json.dumps(obj, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    index.append(name)


for f in sorted((root / "fixtures").glob("R*.json")):
    d = json.loads(f.read_text(encoding="utf-8"))
    case = d["case"]
    if case == "R11":
        write("R11-v1.book.json", book("R11v1", d["versions"]["v1"]["chapters"]))
        for v in d["variants"]:
            write(f"R11-v2{v['variant']}.book.json", book(f"R11v2{v['variant']}", v["versions"]["v2"]["chapters"]))
        continue
    for v in d["variants"]:
        write(f"{case}-{v['variant']}.book.json", book(f"{case}{v['variant']}", v["chapters"]))
        if v.get("hidden"):
            write(f"{case}-{v['variant']}.hidden.json", {"case": case, "variant": v["variant"], "hidden": v["hidden"]})

c = json.loads((root / "fixtures" / "CONTROLS.json").read_text(encoding="utf-8"))
r06 = json.loads((root / "fixtures" / "R06.json").read_text(encoding="utf-8"))
r06b = [v for v in r06["variants"] if v["variant"] == "B"][0]["chapters"][:2]
r01 = json.loads((root / "fixtures" / "R01.json").read_text(encoding="utf-8"))
r01b = [v for v in r01["variants"] if v["variant"] == "B"][0]["chapters"]
for x in c["controls"]:
    if x["id"] in ("X1", "X3", "X4"):
        write(f"{x['id']}.book.json", book(x["id"], x["chapters"]))
        if "queries" in x:
            write(f"{x['id']}.queries.json", x["queries"])
    elif x["id"] == "X2":
        for v in x["variants"]:
            write(f"X2-{v['variant']}.book.json", book(f"X2{v['variant']}", v["chapters"]))
    elif x["id"] == "X5":
        write("X5.book.json", book("X5", r06b))
        write("X5.hidden.json", {"note": x["note"]})
    elif x["id"] == "X6":
        write("X6.book.json", book("X6", r06b))
        write("X6.hidden.json", {"gap": x["gap"]})
    elif x["id"] == "X7":
        write("X7.book.json", book("X7", r01b))
        for i in x["inputs"]:
            if "note" in i:
                write("X7.hidden.json", {"note": i["note"]})
            if "setting" in i:
                # Mapping (recorded in RUN-LOG): fixture "canonical Ines Varro with alias Ines" ->
                # literarynlp.setting.v1 approvedAliases [{alias: Ines, canonical: Ines Varro}].
                aliases = [{"alias": a, "canonical": ch["name"]} for ch in i["setting"]["characters"] for a in ch["aliases"]]
                write("X7.setting.json", {"schema": "literarynlp.setting.v1", "approvedAliases": aliases})

write("INDEX.json", sorted(index))
print(len(index), "files")
