package org.dynamisengine.literarynlp.eval;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.dynamisengine.literarynlp.booknlp.BookNlpImport;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.source.Book;
import org.dynamisengine.literarynlp.source.Citation;

/**
 * Scores imported Python BookNLP output against the same labels and with the same definitions as
 * {@link CastScorer}: a gold mention is matched by exact span; a BookNLP cluster is mapped to the gold
 * character holding most of its matched mentions; a quotation is matched when BookNLP's quotation
 * contains the labelled content. BookNLP always names a speaker, so it never abstains.
 */
public final class BookNlpComparison {
    private BookNlpComparison() {
    }

    /** Scores an import. */
    public static Map<String, Object> score(Book book, BookNlpImport.Result imported, Map<String, Object> labels) {
        Map<String, String> gold = new LinkedHashMap<>();
        for (Map<String, Object> m : Json.objects(labels, "mentions")) {
            gold.put(Anchor.fromJson(m).key(book), Json.str(m, "entity"));
        }
        Map<String, Integer> cluster = new HashMap<>();
        Map<String, String> text = new HashMap<>();
        for (BookNlpImport.Entity e : imported.entities()) {
            if (e.citation() != null) {
                String k = key(e.citation());
                cluster.putIfAbsent(k, e.corefId());
                text.putIfAbsent(k, e.text());
            }
        }
        Map<Integer, Map<String, Integer>> votes = new LinkedHashMap<>();
        for (Map.Entry<String, String> g : gold.entrySet()) {
            Integer c = cluster.get(g.getKey());
            if (c != null) {
                votes.computeIfAbsent(c, x -> new LinkedHashMap<>()).merge(g.getValue(), 1, Integer::sum);
            }
        }
        Map<Integer, String> clusterToGold = new HashMap<>();
        for (Map.Entry<Integer, Map<String, Integer>> v : votes.entrySet()) {
            String best = null;
            int n = -1;
            for (Map.Entry<String, Integer> x : v.getValue().entrySet()) {
                if (x.getValue() > n) {
                    n = x.getValue();
                    best = x.getKey();
                }
            }
            clusterToGold.put(v.getKey(), best);
        }
        int found = 0;
        int wrong = 0;
        List<String> wrongList = new ArrayList<>();
        List<String> keys = new ArrayList<>(gold.keySet());
        for (String k : keys) {
            Integer c = cluster.get(k);
            if (c == null) {
                continue;
            }
            found++;
            if (!gold.get(k).equals(clusterToGold.get(c))) {
                wrong++;
                wrongList.add(k + " '" + text.get(k) + "' in cluster " + c + " (mostly " + clusterToGold.get(c) + ", gold "
                        + gold.get(k) + ")");
            }
        }
        long goldPairs = 0;
        long systemPairs = 0;
        long correctPairs = 0;
        for (int i = 0; i < keys.size(); i++) {
            for (int j = i + 1; j < keys.size(); j++) {
                boolean g = gold.get(keys.get(i)).equals(gold.get(keys.get(j)));
                Integer a = cluster.get(keys.get(i));
                Integer b = cluster.get(keys.get(j));
                boolean s = a != null && a.equals(b);
                goldPairs += g ? 1 : 0;
                systemPairs += s ? 1 : 0;
                correctPairs += g && s ? 1 : 0;
            }
        }
        Map<String, Object> mentions = Json.obj();
        mentions.put("goldMentions", gold.size());
        mentions.put("spanMatched", found);
        mentions.put("linked", found);
        mentions.put("linkedToWrongCharacter", wrong);
        mentions.put("ambiguous", 0);
        mentions.put("goldSamePersonPairs", goldPairs);
        mentions.put("systemSamePersonPairs", systemPairs);
        mentions.put("correctSamePersonPairs", correctPairs);
        mentions.put("wrongLinks", wrongList);

        int goldQuotes = 0;
        int matched = 0;
        int correct = 0;
        int wrongQ = 0;
        int goldUnknown = 0;
        int unknownAttributed = 0;
        List<String> errors = new ArrayList<>();
        for (Map<String, Object> q : Json.objects(labels, "quotes")) {
            goldQuotes++;
            Citation content = Anchor.fromJson(q).resolve(book);
            BookNlpImport.Quote hit = null;
            for (BookNlpImport.Quote b : imported.quotes()) {
                Citation c = b.citation();
                if (c != null && c.paragraphId().equals(content.paragraphId()) && c.start() <= content.start()
                        && c.end() >= content.end() && c.end() - c.start() <= content.end() - content.start() + 4) {
                    hit = b;
                }
            }
            if (hit == null) {
                continue;
            }
            matched++;
            String goldSpeaker = Json.str(q, "speaker", null);
            String got = clusterToGold.get(hit.speakerCorefId());
            if (goldSpeaker == null) {
                goldUnknown++;
                unknownAttributed++;
                errors.add(key(content) + " -> " + hit.speakerPhrase() + " (text does not establish a speaker)");
            } else if (goldSpeaker.equals(got)) {
                correct++;
            } else {
                wrongQ++;
                errors.add(key(content) + " -> " + hit.speakerPhrase() + " [cluster " + hit.speakerCorefId() + " = " + got
                        + "] (gold " + goldSpeaker + ")");
            }
        }
        Map<String, Object> speakers = Json.obj();
        speakers.put("goldQuotes", goldQuotes);
        speakers.put("matchedQuotes", matched);
        speakers.put("correct", correct);
        speakers.put("wrong", wrongQ);
        speakers.put("abstained", 0);
        speakers.put("goldUnknown", goldUnknown);
        speakers.put("goldUnknownAbstained", goldUnknown - unknownAttributed);
        speakers.put("goldUnknownAttributed", unknownAttributed);
        speakers.put("errors", errors);

        Map<String, Object> out = Json.obj();
        out.put("inputSha256", imported.inputSha256());
        out.put("tokens", imported.tokens().size());
        out.put("tokensVerified", imported.tokensVerified());
        out.put("entityRows", imported.entities().size());
        out.put("quotes", imported.quotes().size());
        out.put("mentions", mentions);
        out.put("speakers", speakers);
        return out;
    }

    private static String key(Citation c) {
        return c.paragraphId() + ":" + c.start() + "-" + c.end();
    }
}
