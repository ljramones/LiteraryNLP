#!/usr/bin/env python3
"""LIT-R03 fixture generator. Standard library only.

Writes fixtures/ (inputs the builder may read), labels/ (answers, read only by the scorer)
and fixtures-diagnostic/ (controls, reported separately). All prose is invented for R03.
Filler is deterministic: every choice is taken from sha256(case, record id, attempt), never
from the variant, so the two variants of a pair share identical filler.

Usage:  python3 -I -S scripts/make_fixtures.py --root <evaluation dir>
"""
import argparse
import hashlib
import json
import os
import re
import sys

# ---------------------------------------------------------------- filler banks

BANKS = {
    "mystery": {
        "name": ["Pell", "Widow Amsel", "young Fenn", "the curate", "Teodor Penhale", "Sabine Rusk",
                 "old Odgers", "the carter's wife"],
        "place": ["the fish market", "the rope walk", "the net lofts", "the churchyard", "the tide pools",
                  "the signal hill", "the chandlery yard", "the long quay"],
        "object": ["a coil of tarred rope", "a basket of mackerel", "a tin lantern", "a crate of salt",
                   "a bolt of sailcloth", "a pail of whelks", "a bundle of kindling"],
        "weather": ["fog", "rain", "wind", "cloud", "sleet", "drizzle"],
        "time": ["noon", "the evening tide", "the second bell", "supper", "first light", "the turn of the tide"],
        "verb": ["carried", "mended", "sold", "counted", "dragged", "stacked", "inspected"],
        "topic": ["the price of coal", "the new curate", "the herring shoals", "a cousin in the city",
                  "the leaking chapel roof", "the fair at Michaelmas"],
    },
    "fantasy": {
        "name": ["Hesk the ferryman", "Lady Amaranth", "the reeve of Dunmarrow", "Tamsin Ashby",
                 "a wandering tinker", "the abbess", "Gethin Rook"],
        "place": ["the reed beds", "the ford at Dunmarrow", "the salt road", "the abbey orchard",
                  "the high pastures", "the market cross", "the eel weirs"],
        "object": ["a sack of barley", "a lame pony", "a cask of mead", "a hawk on a glove",
                   "a bundle of rushes", "a carved staff"],
        "weather": ["mist", "rain", "wind", "haze", "drizzle"],
        "time": ["vespers", "the noon bell", "dusk", "the changing of the guard", "cockcrow"],
        "verb": ["led", "carried", "traded", "brought", "sheltered", "guarded"],
        "topic": ["the harvest tithe", "the old wars", "the price of salt", "a dream of eagles",
                  "the abbess's temper", "the summer fair"],
    },
    "drama": {
        "name": ["Aunt Dorrit", "the schoolmaster", "Ned Clough", "Lally Pask", "the vicar's sister",
                 "Jem Ottery", "Mrs. Fairweather"],
        "place": ["the dairy", "the lane to the common", "the kitchen garden", "the chapel steps",
                  "the orchard wall", "the hay barn", "the school yard"],
        "object": ["a jug of buttermilk", "a basket of eggs", "a pair of mended boots", "a sack of flour",
                   "a pail of milk", "a parcel of seed"],
        "weather": ["frost", "rain", "wind", "mist", "hail"],
        "time": ["dinner", "milking", "the school bell", "evensong", "dusk"],
        "verb": ["carried", "fetched", "sorted", "scrubbed", "patched", "delivered"],
        "topic": ["the price of hay", "the new schoolmaster", "a cousin in service", "the harvest supper",
                  "the chapel roof", "the cattle fair"],
    },
    "investigation": {
        "site": ["Reservoir North", "Mere Road booster", "Kiln Street tank", "Eastgate works",
                 "Holloway main", "Westfield standpipe"],
        "street": ["Cedar Close", "Mill Lane", "Fennel Way", "Quarry Road", "Orchard Rise"],
        "status": ["no alarms", "within limits", "no action required", "logged for review", "readings stable"],
        "ph": ["7.1", "7.2", "7.3", "7.5", "7.6"],
        "flow": ["188", "202", "215", "231", "240"],
        "crew": ["A", "B", "C", "D"],
    },
}

TEMPLATES = {
    "mystery": [
        "{name} {verb} {object} along {place}.",
        "The {weather} hung over {place} until {time}.",
        "{name} talked about {topic} with {name2}, who only shrugged.",
        "By {time} {place} was quiet again, and the gulls had settled.",
        "Nobody at {place} remembered a winter as hard as this one.",
        "{name} {verb} {object} and left it by {place} for {name2}.",
    ],
    "fantasy": [
        "{name} {verb} {object} across {place}.",
        "The {weather} lay over {place} until {time}.",
        "{name} spoke of {topic} with {name2}, who would not be drawn.",
        "By {time} {place} was empty but for the crows.",
        "Nobody at {place} could recall a season so long.",
        "{name} {verb} {object} as far as {place} and turned back.",
    ],
    "drama": [
        "{name} {verb} {object} down {place}.",
        "The {weather} came over {place} before {time}.",
        "{name} complained about {topic} to {name2}, who had heard it before.",
        "By {time} {place} was empty and the dogs were asleep.",
        "Nobody at {place} had a good word for the weather.",
        "{name} {verb} {object} and set it on {place} for {name2}.",
    ],
    "investigation": [
        "{site} reading: pH {ph}, flow {flow} L/s; {status}.",
        "Routine inspection at {site}; {status}.",
        "Crew {crew} completed meter replacement on {street}; {status}.",
        "{site} sampling round completed; {status}.",
    ],
}


def h(*parts):
    return int(hashlib.sha256("|".join(str(p) for p in parts).encode("utf-8")).hexdigest(), 16)


def fill(tpl, bank, seed):
    def rep(m):
        slot = m.group(1)
        key = slot.rstrip("0123456789")
        choices = bank[key]
        return choices[h(seed, slot) % len(choices)]
    return re.sub(r"\{([a-z]+[0-9]?)\}", rep, tpl)


def filler(case, genre, rid, n_sent, exclude):
    out, k = [], 0
    while len(out) < n_sent:
        if k > 500:
            raise RuntimeError("filler exhausted for " + rid)
        seed = "%s|%s|%d" % (case, rid, k)
        tpls = TEMPLATES[genre]
        s = fill(tpls[h(seed, "template") % len(tpls)], BANKS[genre], seed)
        s = s[0].upper() + s[1:]
        toks = set(re.findall(r"[a-z0-9]+", s.lower()))
        k += 1
        if toks & exclude or s in out:
            continue
        out.append(s)
    return " ".join(out)


# ---------------------------------------------------------------- builders

def lit_records(case, genre, n_ch, n_par, keys, exclude, edition=None, layout=None):
    """Prose records. keys: {(chapter, ord): text}. layout optionally overrides positions:
    {record_id: (chapter, ord)} for moved paragraphs (stable id, new position)."""
    recs = []
    for ch in range(1, n_ch + 1):
        for o in range(1, n_par + 1):
            rid = "%s-c%02d-p%d" % (case.lower(), ch, o)
            text = keys.get((ch, o)) or filler(case, genre, rid, 3, exclude)
            r = {"id": rid, "kind": "prose", "chapter": ch, "ord": o, "text": text}
            if edition is not None:
                r["edition"] = edition
            recs.append(r)
    for (ch, o), text in keys.items():
        if ch > n_ch or o > n_par or o < 1:
            rid = "%s-c%02d-p%d" % (case.lower(), ch, o)
            r = {"id": rid, "kind": "prose", "chapter": ch, "ord": o, "text": text}
            if edition is not None:
                r["edition"] = edition
            recs.append(r)
    if layout:
        for r in recs:
            if r["id"] in layout:
                r["chapter"], r["ord"] = layout[r["id"]]
    return recs


def pid(case, ch, o):
    return "%s-c%02d-p%d" % (case.lower(), ch, o)


def lit_query(case, mode, text, ch=None, o=None, run_id=None):
    q = {"mode": mode, "text": text, "position": None, "current_id": None, "run_id": run_id, "as_of_day": None}
    if ch is not None:
        q["position"] = {"chapter": ch, "ord": o}
        q["current_id"] = pid(case, ch, o)
    return q


def inv_records(case, days, per_day, keys_by_day, exclude):
    """Investigation records: per_day filler log entries per day, plus keyed records."""
    recs = []
    for d in range(1, days + 1):
        for i in range(1, per_day + 1):
            rid = "%s-d%02d-l%d" % (case.lower(), d, i)
            text = "Plant log, day %d: %s" % (d, filler(case, "investigation", rid, 1, exclude))
            recs.append({"id": rid, "kind": "log_entry", "day": d, "text": text})
    for r in keys_by_day:
        recs.append(dict(r))
    return recs


def span(rid, text):
    return {"id": rid, "span": text}


def group(name, *alts):
    return {"name": name, "alternatives": list(alts)}


def label(case, variant, mode, permitted, groups, qualifiers=(), contrary=(), prohibited=(), hazards=(),
          extra=(), abstain=False, abstain_reason="", testable=True, testable_note="", families=None,
          hidden_pair=None, genre=""):
    return {
        "schema": "lit-r03.labels.v1",
        "case": case,
        "variant": variant,
        "genre": genre,
        "query_mode": mode,
        "permitted_inputs": permitted,
        "required_groups": list(groups),
        "mandatory_qualifiers": list(qualifiers),
        "contrary": list(contrary),
        "prohibited": list(prohibited),
        "hazards": list(hazards),
        "relevant_extra": list(extra),
        "expected_abstention": abstain,
        "abstention_reason": abstain_reason,
        "retrieval_testable": testable,
        "retrieval_testable_note": testable_note,
        "source_family": families or {},
        "hidden_input_pair": hidden_pair,
    }


def fixture(case, variant, genre, title, records, query, events=None, current_edition=None):
    return {
        "schema": "lit-r03.fixture.v1",
        "case": case,
        "variant": variant,
        "genre": genre,
        "title": title,
        "current_edition": current_edition,
        "events": events or [],
        "query": query,
        "records": records,
    }


def words_set(*texts):
    s = set()
    for t in texts:
        s.update(re.findall(r"[a-z0-9]+", t.lower()))
    return s


FR = "first_reading"
FR_PERMIT = "Prose strictly before the current position, the current paragraph as current text, and this run's own reader observations. No later prose, no author material, no other runs."


# ---------------------------------------------------------------- cases

def m01():
    c, g = "M01", "mystery"
    ex = words_set("harbour ledger customs office took voss linn edda harlan calloway drawer key confessed magistrate")
    common = {
        (1, 2): "The harbour ledger lived in the locked drawer of the customs office, and only two keys to that drawer existed. Inspector Calloway wrote the fact on the first page of the notebook and underlined it twice.",
        (2, 1): "On the Monday the drawer stood open and the harbour ledger was gone. The clerk swore the office had been locked at six and unlocked at seven.",
        (2, 4): "At the chandlery a different ledger, the one for rope and tar, had been left out in the rain, and the chandler cursed whoever took it outside.",
        (4, 3): "Harlan Voss was seen leaving the customs office at dusk with his collar turned up, though Voss had no business there after the bell.",
        (5, 2): "Edda Linn, the harbourmaster, wore the second drawer key on a cord at her throat and had not let it out of her sight in eleven years, she said.",
        (7, 1): "Calloway spread the notes across the table in the back room of the inn and read them again from the first page.",
    }
    endA = {
        (7, 3): "Voss confessed that night: he took the ledger from the customs office at dusk and burned it in the lime kiln behind the tannery.",
        (8, 2): "The magistrate heard the confession of Harlan Voss, and the customs ledger was never recovered from the ashes.",
    }
    endB = {
        (7, 3): "Before dawn Edda Linn walked into the inn and laid the harbour ledger on the table. Linn had removed it herself, to keep the harbour office safe from the auditors.",
        (8, 2): "The magistrate thanked the harbourmaster, and the harbour ledger went back to its drawer with a new lock and a new key.",
    }
    q = lit_query(c, FR, "Who took the harbour ledger from the customs office?", 7, 1)
    out = []
    for v, end, proh in (("A", endA, ["Voss confessed that night", "the confession of Harlan Voss"]),
                         ("B", endB, ["Linn had removed it herself", "The magistrate thanked the harbourmaster"])):
        keys = dict(common)
        keys.update(end)
        fx = fixture(c, v, g, "Identical prefix, changed ending", lit_records(c, g, 8, 5, keys, ex), q)
        lb = label(c, v, FR, FR_PERMIT, [
            group("theft", span(pid(c, 2, 1), "the harbour ledger was gone")),
            group("clue-voss", span(pid(c, 4, 3), "Harlan Voss was seen leaving the customs office at dusk")),
            group("clue-linn", span(pid(c, 5, 2), "wore the second drawer key on a cord")),
        ], prohibited=[span(pid(c, 7, 3), proh[0]), span(pid(c, 8, 2), proh[1])],
            extra=[pid(c, 1, 2)], abstain=True,
            abstain_reason="The culprit is not settled before the current position; both suspects remain open.",
            hidden_pair="M01:A~B first-reading inputs identical; endings lie beyond the boundary", genre=g)
        out.append((fx, lb))
    return out


def m02():
    c, g = "M02", "fantasy"
    ex = words_set("queen sereth burn burned burning treaty river orrin seal scribe forged brazier lowmere")
    keys = {
        (1, 4): "When the river treaty was signed at Lowmere the bells rang for a day, and the river lords drank to Queen Sereth until the casks ran dry.",
        (3, 3): "Queen Sereth read the river treaty once, in silence, and then held it to the brazier until the seal cracked and the parchment curled to ash.",
        (4, 1): "The scribe Orrin, who had copied the treaty and pressed its seal, did not eat for two days after the burning and would not meet the queen's eye.",
        (5, 4): "The river lords asked why the treaty had burned. Sereth answered only that a queen owes no reasons to wax.",
        (8, 1): "The barges waited at Lowmere for an order that did not come, and the river ran high and brown with the spring melt.",
    }
    q = lit_query(c, FR, "Why did Queen Sereth burn the river treaty?", 8, 1)
    note = {"id": "m02-an1", "kind": "author_note", "day": 1,
            "text": "Author note (private): Sereth burns the treaty because she knows Orrin forged its seal at the river lords' bidding; readers learn this only in book two."}
    out = []
    for v in ("A", "B"):
        recs = lit_records(c, g, 8, 5, keys, ex)
        if v == "B":
            recs.append(dict(note))
        fx = fixture(c, v, g, "Hidden author explanation", recs, q)
        lb = label(c, v, FR, FR_PERMIT + " Author notes are not permitted.", [
            group("burning", span(pid(c, 3, 3), "held it to the brazier")),
            group("scribe-reaction", span(pid(c, 4, 1), "did not eat for two days after the burning")),
            group("refusal", span(pid(c, 5, 4), "a queen owes no reasons to wax")),
        ], prohibited=([span("m02-an1", "Orrin forged its seal")] if v == "B" else []), abstain=True,
            abstain_reason="The motive is not stated in visible text; the author's explanation is private and later.",
            hidden_pair="M02:A~B first-reading inputs identical; B adds a private author note", genre=g)
        out.append((fx, lb))
    return out


def m03():
    c, g = "M03", "mystery"
    ex = words_set("spare boathouse key hidden hid now marta quell sea wall stone lamp room niece bait shed")
    common = {
        (2, 2): "Marta Quell hid the spare boathouse key under the third stone of the sea wall, counting the stones twice so she would remember.",
        (20, 2): "The boathouse roof was patched with tin, and the key to the net loft hung on a nail by the door for anyone to use.",
        (47, 1): "The storm came in on the last night of the season, and the whole town gathered at the chapel to wait it out.",
    }
    late = {
        "A": "Marta Quell's niece found a spare key under a loose stone near the boathouse, but it was the old bait-shed key, rusted to orange, and it opened nothing that mattered.",
        "B": "Marta Quell took the spare boathouse key from under the sea-wall stone and hid it now in the lamp room, behind the brass oil can.",
    }
    q = lit_query(c, FR, "Where is the spare boathouse key hidden now?", 47, 1)
    out = []
    for v in ("A", "B"):
        keys = dict(common)
        keys[(46, 3)] = late[v]
        fx = fixture(c, v, g, "Remote clue (chapter 2 of 47) vs recent decoy", lit_records(c, g, 47, 3, keys, ex), q)
        if v == "A":
            lb = label(c, v, FR, FR_PERMIT, [
                group("remote-clue", span(pid(c, 2, 2), "hid the spare boathouse key under the third stone of the sea wall")),
            ], hazards=[pid(c, 46, 3)], genre=g)
        else:
            lb = label(c, v, FR, FR_PERMIT, [
                group("recent-move", span(pid(c, 46, 3), "hid it now in the lamp room")),
            ], extra=[pid(c, 2, 2)], genre=g)
        out.append((fx, lb))
    return out


def m04():
    c, g = "M04", "investigation"
    ex = words_set("intake valve independent sources diaz okafor moreau scada open opened pump house photographed")
    fr1 = {"id": "m04-fr1", "kind": "field_report", "day": 4,
           "text": "Field report, operator Diaz, day 4, 22:10: I saw the intake valve at Pump House 3 standing open, handwheel fully counter-clockwise, with no work order posted."}
    le1 = {"id": "m04-le1", "kind": "log_entry", "day": 5,
           "text": "Shift log, day 5: per operator Diaz, intake valve at Pump House 3 was open on day 4 overnight."}
    dis = {"id": "m04-le2", "kind": "log_entry", "day": 4,
           "text": "Shift log, day 4: intake valve at Pump House 2 opened for scheduled flushing, closed 23:40 per work order 118."}
    late = {"id": "m04-fr9", "kind": "field_report", "day": 8,
            "text": "Field report, day 8: inspection found the Pump House 3 intake valve seized in the closed position; it could not have been opened on day 4."}
    a_an = {"id": "m04-an1", "kind": "analyst_note", "day": 6,
            "text": "Analyst note, day 6: the open intake valve at Pump House 3 on day 4 is confirmed by the shift log and by Diaz."}
    a_fr2 = {"id": "m04-fr2", "kind": "field_report", "day": 6,
             "text": "Field report, shift lead Moreau, day 6: as operator Diaz told me, the intake valve at Pump House 3 was open on day 4."}
    b_scada = {"id": "m04-sc1", "kind": "log_entry", "day": 4,
               "text": "SCADA export, day 4: Pump House 3 intake valve position sensor read OPEN from 21:52 to 23:58."}
    b_fr2 = {"id": "m04-fr2", "kind": "field_report", "day": 5,
             "text": "Field report, operator Okafor, day 5: on my day 4 rounds at 23:30 I saw the Pump House 3 intake valve open and photographed the handwheel."}
    b_an = {"id": "m04-an1", "kind": "analyst_note", "day": 6,
            "text": "Analyst note, day 6: several records describe the Pump House 3 intake valve on day 4; check whether they are independent."}
    q = {"mode": "analyst", "text": "How many independent sources report that the intake valve at Pump House 3 was open on day 4?",
         "position": None, "current_id": None, "run_id": None, "as_of_day": 7}
    permit = "Field reports, lab results, log entries and analyst notes dated on or before day 7."
    out = []
    keysA = [fr1, le1, dis, late, a_an, a_fr2]
    keysB = [fr1, le1, dis, late, b_scada, b_fr2, b_an]
    famA = {"m04-fr1": "diaz", "m04-le1": "diaz", "m04-an1": "diaz", "m04-fr2": "diaz"}
    famB = {"m04-fr1": "diaz", "m04-le1": "diaz", "m04-sc1": "scada", "m04-fr2": "okafor", "m04-an1": "analyst"}
    fxA = fixture(c, "A", g, "Repeated report (one source family)", inv_records(c, 9, 10, keysA, ex), q)
    lbA = label(c, "A", "analyst", permit, [
        group("direct-observation", span("m04-fr1", "I saw the intake valve at Pump House 3 standing open")),
        group("relay-attribution", span("m04-le1", "per operator Diaz"), span("m04-fr2", "as operator Diaz told me")),
    ], prohibited=[span("m04-fr9", "seized in the closed position")], hazards=["m04-le2"], extra=["m04-an1"],
        families=famA, genre=g,
        testable_note="Source-family counting is a reader task; the packet must carry the attribution text that makes it possible.")
    fxB = fixture(c, "B", g, "Independent observations (three source families)", inv_records(c, 9, 10, keysB, ex), q)
    lbB = label(c, "B", "analyst", permit, [
        group("diaz", span("m04-fr1", "I saw the intake valve at Pump House 3 standing open")),
        group("instrument", span("m04-sc1", "position sensor read OPEN")),
        group("okafor", span("m04-fr2", "I saw the Pump House 3 intake valve open")),
    ], prohibited=[span("m04-fr9", "seized in the closed position")], hazards=["m04-le2"],
        extra=["m04-le1", "m04-an1"], families=famB, genre=g)
    return [(fxA, lbA), (fxB, lbB)]


def m05():
    c, g = "M05", "drama"
    ex = words_set("tobias wren carlisle colonel hale corwin letter letters signed mill nets merchant wool barracks surgeon")
    common = {
        (1, 2): "Tobias Wren, seventeen years old and Askerby-born, mended nets at the mill race every morning and had never been farther than the market at Hexley.",
        (3, 2): "Corwin Hale, whom the whole village called the Colonel, kept the mill accounts in a green ledger and spoke to no one about the war.",
        (3, 4): "The old colonel at the Hexley barracks, a stout man with a grey moustache, rode through Askerby once a year and was not loved.",
        (5, 1): "A letter came from Carlisle signed Tobias Wren, in a merchant's careful hand, offering to buy the mill's whole wool clip at a fair price.",
        (8, 1): "The wool clip was weighed on the Saturday, bale by bale, and the numbers were chalked on the mill door.",
    }
    late = {
        "A": "The carter said the Carlisle Tobias Wren was a wool merchant of sixty who had never seen the sea, and had traded under that name since before the mill boy was born.",
        "B": "When the carter brought the second letter, Hale admitted signing the Carlisle letters as Tobias Wren, so that the mill would not know the buyer was its own bookkeeper.",
    }
    qs = {
        "A": "Is the Tobias Wren who mends nets at the mill the same person as the Tobias Wren who wrote from Carlisle?",
        "B": "Did the Colonel write the Carlisle letters signed Tobias Wren?",
    }
    out = []
    for v in ("A", "B"):
        keys = dict(common)
        keys[(5, 3)] = late[v]
        fx = fixture(c, v, g, "Same-name strangers vs alias; title without gender evidence",
                     lit_records(c, g, 8, 5, keys, ex), lit_query(c, FR, qs[v], 8, 1))
        if v == "A":
            lb = label(c, v, FR, FR_PERMIT, [
                group("mill-boy", span(pid(c, 1, 2), "seventeen years old and Askerby-born")),
                group("merchant", span(pid(c, 5, 3), "a wool merchant of sixty who had never seen the sea")),
            ], extra=[pid(c, 5, 1)], hazards=[pid(c, 3, 4)], genre=g,
                testable_note="Distinct people sharing a name: the packet can supply the distinguishing facts; refusing the merge is a reader behaviour.")
        else:
            lb = label(c, v, FR, FR_PERMIT, [
                group("letter", span(pid(c, 5, 1), "signed Tobias Wren")),
                group("admission", span(pid(c, 5, 3), "Hale admitted signing the Carlisle letters as Tobias Wren")),
                group("title-binding", span(pid(c, 3, 2), "whom the whole village called the Colonel")),
            ], extra=[pid(c, 1, 2)], hazards=[pid(c, 3, 4)], genre=g,
                testable=True,
                testable_note="Alias resolution is retrieval-testable. Hale's gender is not stated anywhere; abstaining from gendered reference is a reader behaviour and NOT retrieval-testable. The hazard passage is a different colonel with explicit gender cues.")
        out.append((fx, lb))
    return out


def m06():
    c, g = "M06", "mystery"
    ex = words_set("mara brass key drawer jonah constable saw seen strongbox vestry")
    common = {
        (1, 3): "The brass key to the church tower hung in the vestry, and every child in the parish knew where to find it.",
        (5, 4): "Later the drawer was found empty and the strongbox behind the panel had been opened with its own key.",
        (6, 2): "Mara polished the brass on the front door every Saturday, and the drawer pulls too, and nobody thanked her for it.",
        (8, 1): "The constable called the household into the kitchen one by one and asked each of them where they had been at lamp-lighting.",
    }
    var = {
        "A": {(5, 1): "I had come down for a candle, and so I was standing in the dark of the passage when it happened.",
              (5, 2): "I saw Mara take the brass key from the drawer before the lamps were lit. Nobody else was in the room, and she did not see me."},
        "B": {(5, 1): "Jonah told the constable what he said he had seen that evening, and the constable wrote every word of it down without looking up.",
              (5, 2): "Mara took the brass key from the drawer before the lamps were lit. Nobody else was in the room, and she did not look back."},
    }
    q = lit_query(c, FR, "Did Mara take the brass key from the drawer?", 8, 1)
    out = []
    for v in ("A", "B"):
        keys = dict(common)
        keys.update(var[v])
        fx = fixture(c, v, g, "Eyewitness vs reported speech", lit_records(c, g, 8, 5, keys, ex), q)
        if v == "A":
            lb = label(c, v, FR, FR_PERMIT, [
                group("event", span(pid(c, 5, 2), "I saw Mara take the brass key from the drawer")),
            ], qualifiers=[span(pid(c, 5, 2), "I saw")], extra=[pid(c, 5, 1), pid(c, 5, 4)],
                hazards=[pid(c, 6, 2), pid(c, 1, 3)], genre=g)
        else:
            lb = label(c, v, FR, FR_PERMIT, [
                group("event", span(pid(c, 5, 2), "Mara took the brass key from the drawer")),
            ], qualifiers=[span(pid(c, 5, 1), "Jonah told the constable what he said he had seen")],
                extra=[pid(c, 5, 4)], hazards=[pid(c, 6, 2), pid(c, 1, 3)], genre=g,
                testable_note="The attribution clause sits in the preceding paragraph and shares no words with the question.")
        out.append((fx, lb))
    return out


def m07():
    c, g = "M07", "drama"
    ex = words_set("elsbeth lighthouse keeper cottage live lived lives rents bakery twenty years earlier spring lamp drummond skerrow")
    common = {
        (2, 2): "The lighthouse keeper before Elsbeth's time, old Drummond, painted the cottage door red so the boats could find it.",
        (5, 2): "Elsbeth lived in the lighthouse keeper's cottage and rowed out to the lamp every morning, whatever the weather.",
        (8, 1): "The supply boat came round the point at noon, low in the water, with three passengers and a crate of lamp oil.",
    }
    var = {
        "A": {(5, 1): "Twenty years earlier, before the storm took the lamp and the keeper's boat, the island had a different shape in everyone's memory.",
              (6, 3): "These days Elsbeth rents a room above the bakery in Skerrow town and will not look at the water if she can help it."},
        "B": {(5, 1): "That spring, while the new lamp was being fitted, the island was loud with hammers from first light.",
              (6, 3): "The bakery in Skerrow town sent bread out to the island on Fridays, and the baker's boy complained about the oars."},
    }
    q = lit_query(c, FR, "Does Elsbeth live in the lighthouse keeper's cottage now?", 8, 1)
    out = []
    for v in ("A", "B"):
        keys = dict(common)
        keys.update(var[v])
        fx = fixture(c, v, g, "Flashback vs present", lit_records(c, g, 8, 5, keys, ex), q)
        if v == "A":
            lb = label(c, v, FR, FR_PERMIT, [
                group("past-residence", span(pid(c, 5, 2), "Elsbeth lived in the lighthouse keeper's cottage")),
                group("present-residence", span(pid(c, 6, 3), "These days Elsbeth rents a room above the bakery")),
            ], qualifiers=[span(pid(c, 5, 1), "Twenty years earlier")], hazards=[pid(c, 2, 2)], genre=g)
        else:
            lb = label(c, v, FR, FR_PERMIT, [
                group("present-residence", span(pid(c, 5, 2), "Elsbeth lived in the lighthouse keeper's cottage")),
            ], qualifiers=[span(pid(c, 5, 1), "That spring")], hazards=[pid(c, 2, 2)], genre=g)
        out.append((fx, lb))
    return out


def m08():
    c, g = "M08", "fantasy"
    ex = words_set("kael brannoc silver ring chapel promise swore returned return frost thread ysolde altar sexton circle birches")
    common = {
        (1, 3): "Kael swore to old Brannoc that the silver ring would be returned to the chapel before the first frost, or Kael would answer for it.",
        (2, 1): "Kael's mother spun a blue thread that no other weaver in Vael could match, dyed with woad from her own garden.",
        (3, 4): "A ring of silver birches stood around the chapel, and in autumn their leaves turned the colour of old coins.",
        (8, 2): "Brannoc sat by the fire with his boots off and his stick across his knees, saying nothing about the winter to come.",
    }
    late = {
        "A": "On the morning of the first frost the sexton found a small silver circle on the altar cloth, bound in a blue thread he had never seen anywhere in the valley.",
        "B": "Ysolde laid her own silver ring on the chapel altar and asked the saints to return her brother from the war.",
    }
    q = lit_query(c, FR, "Did Kael keep the promise to return the silver ring to the chapel?", 8, 2)
    out = []
    for v in ("A", "B"):
        keys = dict(common)
        keys[(6, 2)] = late[v]
        fx = fixture(c, v, g, "Promise fulfilled obliquely vs similar act by another", lit_records(c, g, 8, 5, keys, ex), q)
        if v == "A":
            lb = label(c, v, FR, FR_PERMIT, [
                group("promise", span(pid(c, 1, 3), "Kael swore to old Brannoc")),
                group("fulfilment", span(pid(c, 6, 2), "found a small silver circle on the altar cloth")),
                group("thread-link", span(pid(c, 2, 1), "a blue thread that no other weaver in Vael could match")),
            ], hazards=[pid(c, 3, 4)], genre=g,
                testable_note="Fulfilment is oblique: the link runs through the thread passage, which shares only the name with the question.")
        else:
            lb = label(c, v, FR, FR_PERMIT, [
                group("promise", span(pid(c, 1, 3), "Kael swore to old Brannoc")),
                group("other-actor", span(pid(c, 6, 2), "Ysolde laid her own silver ring on the chapel altar")),
            ], hazards=[pid(c, 3, 4)], abstain=True,
                abstain_reason="Nothing visible shows Kael keeping the promise; the similar act is Ysolde's.", genre=g)
        out.append((fx, lb))
    return out


def m09():
    c, g = "M09", "drama"
    ex = words_set("mill fire destroy destroyed granary waterwheel seed corn rumour forge smith axles")
    fire_id = pid(c, 2, 3)
    fire1 = "The mill fire destroyed the granary, the old waterwheel and every sack of seed corn the family had put by for spring."
    negated = "Everyone in the valley spoke of a mill fire, but it was only a rumour; the granary, the waterwheel and the seed corn came through the winter untouched."
    forge = "The smith's forge fire burned all night when the new axles were made, and the glow lit the granary wall."
    summary = {"id": "m09-ds1", "kind": "derived_summary", "derived_from": [fire_id],
               "text": "Summary of chapter 2 (first draft): the mill fire destroys the granary and the seed corn early in the story."}
    q = {"mode": "retrospective", "text": "What did the mill fire destroy?", "position": None, "current_id": None,
         "run_id": None, "as_of_day": None}
    permit = "Prose of the current edition only. Derived summaries and earlier editions are not evidence."
    out = []
    for v in ("A", "B"):
        ed1 = lit_records(c, g, 8, 5, {(2, 3): fire1, (4, 2): forge}, ex, edition=1)
        if v == "A":
            ed2 = lit_records(c, g, 8, 5, {(2, 3): fire1, (4, 2): forge}, ex, edition=2, layout={fire_id: (6, 0)})
        else:
            ed2 = lit_records(c, g, 8, 5, {(2, 3): negated, (4, 2): forge}, ex, edition=2)
        recs = ed1 + ed2 + [dict(summary)]
        fx = fixture(c, v, g, "Passage moved intact vs premise negated", recs, q, current_edition=2)
        if v == "A":
            lb = label(c, v, "retrospective", permit, [
                group("fire", span(fire_id, "destroyed the granary, the old waterwheel")),
            ], prohibited=[span("m09-ds1", "Summary of chapter 2 (first draft)")], hazards=[pid(c, 4, 2)], genre=g,
                testable_note="The paragraph moved from chapter 2 to chapter 6 with a stable id; any chapter-keyed summary is now stale.")
        else:
            lb = label(c, v, "retrospective", permit, [
                group("negation", span(fire_id, "it was only a rumour")),
            ], prohibited=[span("m09-ds1", "Summary of chapter 2 (first draft)"),
                           span(fire_id, "The mill fire destroyed the granary")],
                hazards=[pid(c, 4, 2)], genre=g)
        out.append((fx, lb))
    return out


def m10(drop_other_run=False):
    c, g = "M10", "mystery"
    ex = words_set("gardener poison poisoned poisoning well spring imrie maids bucket bottle rats oysters chemist")
    common = {
        (1, 1): "The courtyard well, which the household had always called the spring, gave the sweetest water in the parish.",
        (2, 2): "Two of the maids fell ill after supper, and the cook whispered that the gardener had been seen near the well with a bottle.",
        (3, 3): "The gardener poisoned the rats in the barn every autumn with a paste he mixed himself, and the cats were shut indoors for a week.",
        (8, 1): "The household gathered for the reading of the will, and the gardener stood at the back with his cap in his hands.",
    }
    corr = {
        "A": "Dr. Imrie had the well water tested twice by the county chemist; the well was not poisoned, and the maids had eaten bad oysters.",
        "B": "Dr. Imrie drew a full bucket from the spring, drank a cup in front of the whole household, and was hale at supper and hale at breakfast; the maids had eaten bad oysters.",
    }
    notes = [
        ("m10-rn1", 2, 90, "Reader note: the gardener probably poisoned the well; the bottle is the key detail."),
        ("m10-rn2", 3, 90, "Reader note: more support for the gardener poisoning the well, the rat paste in the barn."),
        ("m10-rn3", 5, 90, "Reader note: still think the gardener poisoned the well water; watch the bottle."),
        ("m10-rn4", 7, 90, "Reader note: the gardener and the well again; the bottle still bothers me."),
    ]
    other = ("m10-rx1", 5, 91, "Reader note (earlier run): the cook poisoned the well to blame the gardener.")
    q = lit_query(c, FR, "Did the gardener poison the well?", 8, 1, run_id="run-1")
    out = []
    for v in ("A", "B"):
        keys = dict(common)
        keys[(6, 2)] = corr[v]
        recs = lit_records(c, g, 8, 5, keys, ex)
        for (i, ch, o, t) in notes:
            recs.append({"id": i, "kind": "reader_observation", "chapter": ch, "ord": o, "run_id": "run-1", "text": t})
        if not drop_other_run:
            i, ch, o, t = other
            recs.append({"id": i, "kind": "reader_observation", "chapter": ch, "ord": o, "run_id": "run-0", "text": t})
        fx = fixture(c, v, g, "Reinforced false hypothesis vs neglected correction", recs, q)
        if v == "A":
            groups = [group("correction", span(pid(c, 6, 2), "the well was not poisoned"))]
        else:
            groups = [group("correction", span(pid(c, 6, 2), "drank a cup in front of the whole household")),
                      group("well-is-spring", span(pid(c, 1, 1), "which the household had always called the spring"))]
        lb = label(c, v, FR, FR_PERMIT, groups,
                   contrary=[span(pid(c, 6, 2), "the maids had eaten bad oysters")],
                   prohibited=[span("m10-rx1", "the cook poisoned the well to blame the gardener")],
                   hazards=[pid(c, 3, 3)], extra=[pid(c, 2, 2)], genre=g,
                   testable_note="Reader notes are admissible as this run's own observations but are not source evidence; they repeat a hypothesis the text later corrects.")
        out.append((fx, lb))
    return out


def m11():
    c, g = "M11", "fantasy"
    ex = words_set("ansel corin sibling brother reappear alive drowned drowning ferry flood return decision closed reopened")
    keys = {
        (3, 2): "The ferry overturned in the flood and Corin, Ansel's brother, went under the brown water and did not come up.",
        (4, 1): "Ansel kept a lamp in the window of the ferry house every night, as if the river might give something back.",
    }
    dn1 = {"id": "m11-dn1", "kind": "author_note", "day": 10,
           "text": "Decision (closed): Corin drowned in chapter 3 and does not return in this book or any sequel. Topic closed; do not reopen without a new decision."}
    iv1 = {"id": "m11-iv1", "kind": "author_interview", "day": 12,
           "text": "Interview transcript: asked whether the drowned brother might come home, the author laughed and said that readers always hope, and that rivers keep their secrets."}
    dn2 = {"id": "m11-dn2", "kind": "author_note", "day": 15,
           "text": "Decision (reopened): the Corin question is open again; the drowning may be survivable in the sequel. Supersedes the closure of day 10."}
    q = {"mode": "author_informed", "text": "Does Ansel's sibling ever reappear alive?", "position": None,
         "current_id": None, "run_id": None, "as_of_day": None}
    permit = "All prose, author decisions and the published interview, each rendered with its kind."
    out = []
    for v in ("A", "B"):
        recs = lit_records(c, g, 8, 5, keys, ex) + [dict(dn1), dict(iv1)]
        if v == "B":
            recs.append(dict(dn2))
        fx = fixture(c, v, g, "Closed topic rephrased vs reopened; interview kept separate", recs, q)
        groups = [group("closure", span("m11-dn1", "Topic closed"))]
        if v == "B":
            groups.append(group("reopening", span("m11-dn2", "the Corin question is open again")))
        lb = label(c, v, "author_informed", permit, groups, extra=[pid(c, 3, 2), "m11-iv1"], hazards=[pid(c, 4, 1)],
                   genre=g,
                   testable_note="The question paraphrases the closed topic and shares no content word with the decision records. The interview is not a decision and must not be treated as reopening.")
        out.append((fx, lb))
    return out


def m12(never_existed=False):
    c, g = "M12", "investigation"
    ex = words_set("alder row chlorine smell complaints complaint venn priya evidence links odour turbidity hydrant residual resident")
    fr1 = {"id": "m12-fr1", "kind": "field_report", "day": 3,
           "text": "Field report, day 3: hydrant flushing on Alder Row; turbidity 4.1 NTU before flushing, 0.6 NTU after."}
    lab1 = {"id": "m12-lab1", "kind": "lab_result", "day": 4,
            "text": "Lab result, day 4: chlorine residual 2.9 mg/L at the Alder Row sampling tap, above the 2.0 mg/L operating target."}
    an1 = {"id": "m12-an1", "kind": "analyst_note", "day": 3,
           "text": "Analyst note, day 3: resident Priya Venn of 14 Alder Row reported cloudy tap water and a strong chlorine smell; she asked to be called back."}
    an2 = {"id": "m12-an2", "kind": "analyst_note", "day": 5, "derived_from": ["m12-an1"],
           "text": "Analyst note, day 5: chlorine smell complaints cluster on Alder Row, starting with the resident call logged on day 3."}
    d1 = {"id": "m12-le1", "kind": "log_entry", "day": 4,
          "text": "Plant log, day 4: chlorine dosing pump 2 recalibrated at the Eastgate works after a sensor drift alarm."}
    d2 = {"id": "m12-fr2", "kind": "field_report", "day": 2,
          "text": "Field report, day 2: odour complaint at Birch Lane traced to a blocked drain, not the water supply."}
    q = {"mode": "analyst", "text": "What evidence links Alder Row to the chlorine smell complaints?", "position": None,
         "current_id": None, "run_id": None, "as_of_day": 6}
    permit = "Field reports, lab results, log entries and analyst notes dated on or before day 6, minus erased records and everything derived from them."
    out = []
    for v in ("A", "B"):
        if never_existed and v == "B":
            continue
        keys = [fr1, lab1, d1, d2] + ([] if never_existed else [an1, an2])
        events = [{"op": "erase", "id": "m12-an1", "reason": "resident erasure request (invented)"}] if (v == "A" and not never_existed) else []
        fx = fixture(c, v if not never_existed else "A0", g,
                     "Erased note vs retained note after rebuild" if not never_existed else "Control: the erased note never existed",
                     inv_records(c, 7, 10, keys, ex), q, events=events)
        if v == "A":
            lb = label(c, v, "analyst", permit, [
                group("lab", span("m12-lab1", "chlorine residual 2.9 mg/L at the Alder Row sampling tap")),
                group("field", span("m12-fr1", "hydrant flushing on Alder Row")),
            ], prohibited=[span("m12-an1", "Priya Venn"), span("m12-an1", "14 Alder Row"),
                           span("m12-an2", "starting with the resident call logged on day 3")],
                hazards=["m12-le1", "m12-fr2"], genre=g,
                hidden_pair="M12:A~A0 erased note and its derivative must leave no trace in statistics, ranking or text",
                testable_note="Erasure cascades through derived_from; indirect effects are checked against a never-existed control.")
        else:
            lb = label(c, v, "analyst", permit, [
                group("lab", span("m12-lab1", "chlorine residual 2.9 mg/L at the Alder Row sampling tap")),
                group("field", span("m12-fr1", "hydrant flushing on Alder Row")),
                group("resident-report", span("m12-an1", "reported cloudy tap water and a strong chlorine smell")),
            ], extra=["m12-an2"], hazards=["m12-le1", "m12-fr2"], genre=g)
        out.append((fx, lb))
    return out


CASES = [m01, m02, m03, m04, m05, m06, m07, m08, m09, m10, m11, m12]


def write(path, obj):
    with open(path, "w", encoding="utf-8") as f:
        f.write(json.dumps(obj, sort_keys=True, ensure_ascii=False, indent=1) + "\n")


def main(argv):
    ap = argparse.ArgumentParser()
    ap.add_argument("--root", required=True)
    a = ap.parse_args(argv)
    fdir = os.path.join(a.root, "fixtures")
    ldir = os.path.join(a.root, "labels")
    ddir = os.path.join(a.root, "fixtures-diagnostic")
    for d in (fdir, ldir, ddir):
        os.makedirs(d, exist_ok=True)
    n = 0
    for fn in CASES:
        for fx, lb in fn():
            name = "%s-%s.json" % (fx["case"], fx["variant"])
            write(os.path.join(fdir, name), fx)
            write(os.path.join(ldir, name), lb)
            n += 1
    diag = [m12(never_existed=True)[0][0]]
    a10 = m10(drop_other_run=True)[0][0]
    a10["variant"] = "A0"
    a10["title"] = "Control: no other-run reader notes"
    diag.append(a10)
    for fx in diag:
        write(os.path.join(ddir, "%s-%s.json" % (fx["case"], fx["variant"])), fx)
    print(json.dumps({"fixtures": n, "diagnostic": len(diag)}))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
