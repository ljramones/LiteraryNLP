package org.dynamisengine.literarynlp.eval;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.dynamisengine.literarynlp.cast.Cast;
import org.dynamisengine.literarynlp.cast.Mention;
import org.dynamisengine.literarynlp.events.Event;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.source.Book;

/** Scores events against labelled events, attribute by attribute, with raw counts. */
public final class EventScorer {
    private EventScorer() {
    }

    /** Per-attribute agreement over the labelled events whose trigger the system found. */
    public static Map<String, Object> score(Book book, Cast cast, List<Event> events, Map<String, Object> labels) {
        Map<String, String> goldMention = new HashMap<>();
        for (Map<String, Object> m : Json.objects(labels, "mentions")) {
            goldMention.put(Anchor.fromJson(m).key(book), Json.str(m, "entity"));
        }
        Map<String, Mention> systemMention = new HashMap<>();
        for (Mention m : cast.mentions()) {
            if (m.type() != Mention.Type.PRONOUN) {
                systemMention.put(m.paragraphId() + ":" + m.start() + "-" + m.end(), m);
            }
        }
        Map<String, String> entityToGold = CastScorer.mapEntities(cast, goldMention, systemMention);
        Map<String, Event> byTrigger = new HashMap<>();
        for (Event e : events) {
            byTrigger.put(e.trigger().paragraphId() + ":" + e.trigger().start() + "-" + e.trigger().end(), e);
        }
        int gold = 0;
        int found = 0;
        String[] names = {"polarity", "modality", "stance", "subject", "source", "time"};
        int[] correct = new int[names.length];
        int[] wrong = new int[names.length];
        int[] abstained = new int[names.length];
        int[] total = new int[names.length];
        List<String> disagreements = new ArrayList<>();
        for (Map<String, Object> g : Json.objects(labels, "events")) {
            gold++;
            Anchor a = new Anchor(Json.str(g, "p"), Json.str(g, "trigger"), Json.integer(g, "occ", 1));
            Event e = byTrigger.get(a.key(book));
            if (e == null) {
                disagreements.add(Json.str(g, "id") + " trigger '" + a.text() + "' not found");
                continue;
            }
            found++;
            String[] want = {Json.str(g, "polarity"), Json.str(g, "modality"), Json.str(g, "stance"),
                Json.str(g, "subject", null), Json.str(g, "source"), Json.str(g, "time", null)};
            String sourceGot = "NARRATOR".equals(e.source()) || "UNKNOWN".equals(e.source()) ? e.source()
                    : entityToGold.getOrDefault(e.source(), "?");
            String[] got = {e.polarity().name(), e.modality().name(), e.stance().name(),
                e.subject() == null ? null : entityToGold.getOrDefault(e.subject(), "?"), sourceGot,
                e.time() == null ? null : e.time().citation().text()};
            for (int i = 0; i < names.length; i++) {
                if (want[i] == null) {
                    continue;
                }
                total[i]++;
                if (got[i] == null) {
                    abstained[i]++;
                    disagreements.add(Json.str(g, "id") + " " + names[i] + ": expected " + want[i] + ", abstained");
                } else if (want[i].equals(got[i])) {
                    correct[i]++;
                } else {
                    wrong[i]++;
                    disagreements.add(Json.str(g, "id") + " " + names[i] + ": expected " + want[i] + ", got " + got[i]);
                }
            }
        }
        Map<String, Object> m = Json.obj();
        m.put("goldEvents", gold);
        m.put("triggersFound", found);
        m.put("systemEvents", events.size());
        for (int i = 0; i < names.length; i++) {
            Map<String, Object> x = Json.obj();
            x.put("labelled", total[i]);
            x.put("correct", correct[i]);
            x.put("wrong", wrong[i]);
            x.put("abstained", abstained[i]);
            m.put(names[i], x);
        }
        m.put("disagreements", disagreements);
        return m;
    }
}
