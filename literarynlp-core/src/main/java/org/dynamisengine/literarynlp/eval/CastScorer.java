package org.dynamisengine.literarynlp.eval;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.dynamisengine.literarynlp.cast.Cast;
import org.dynamisengine.literarynlp.cast.Mention;
import org.dynamisengine.literarynlp.cast.MentionLink;
import org.dynamisengine.literarynlp.cast.QuoteAttribution;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.source.Book;
import org.dynamisengine.literarynlp.source.Citation;

/**
 * Scores a cast against hand labels with raw counts. Labels are read here only; no extraction code
 * depends on this package.
 *
 * <p>A system entity is mapped to the labelled entity that most of its labelled mentions carry. A
 * link to an entity mapped elsewhere, or to an unmapped entity, counts as wrong. Abstentions
 * (ambiguous or unresolved) are counted separately and are never counted as correct, except where the
 * labels say the text does not establish the answer.
 */
public final class CastScorer {
    private CastScorer() {
    }

    /** Scores mentions, identity links, speakers, addressees and hearers. */
    public static Map<String, Object> score(Book book, Cast cast, Map<String, Object> labels,
                                            Map<String, String> forcedSpeakers) {
        Map<String, String> goldMention = new LinkedHashMap<>();
        for (Map<String, Object> m : Json.objects(labels, "mentions")) {
            goldMention.put(Anchor.fromJson(m).key(book), Json.str(m, "entity"));
        }
        Map<String, Mention> systemMention = new HashMap<>();
        for (Mention m : cast.mentions()) {
            if (m.type() != Mention.Type.PRONOUN) {
                systemMention.put(m.paragraphId() + ":" + m.start() + "-" + m.end(), m);
            }
        }
        Map<String, String> entityToGold = mapEntities(cast, goldMention, systemMention);

        Map<String, Object> out = Json.obj();
        out.put("mentions", scoreMentions(cast, goldMention, systemMention, entityToGold));
        out.put("speakers", scoreSpeakers(book, cast, labels, entityToGold, null));
        if (forcedSpeakers != null) {
            out.put("speakersBaseline", scoreSpeakers(book, cast, labels, entityToGold, forcedSpeakers));
        }
        out.put("addressees", scoreAddressees(book, cast, labels, entityToGold));
        out.put("hearers", scoreHearers(book, cast, labels, entityToGold));
        return out;
    }

    static Map<String, String> mapEntities(Cast cast, Map<String, String> goldMention, Map<String, Mention> systemMention) {
        Map<String, Map<String, Integer>> votes = new LinkedHashMap<>();
        for (Map.Entry<String, String> g : goldMention.entrySet()) {
            Mention m = systemMention.get(g.getKey());
            if (m == null) {
                continue;
            }
            MentionLink l = cast.links().get(m.id());
            if (l != null && l.status() == MentionLink.Status.LINKED) {
                votes.computeIfAbsent(l.entityId(), k -> new LinkedHashMap<>()).merge(g.getValue(), 1, Integer::sum);
            }
        }
        Map<String, String> out = new HashMap<>();
        for (Map.Entry<String, Map<String, Integer>> e : votes.entrySet()) {
            String best = null;
            int n = -1;
            for (Map.Entry<String, Integer> v : e.getValue().entrySet()) {
                if (v.getValue() > n) {
                    n = v.getValue();
                    best = v.getKey();
                }
            }
            out.put(e.getKey(), best);
        }
        return out;
    }

    private static Map<String, Object> scoreMentions(Cast cast, Map<String, String> gold, Map<String, Mention> sys,
                                                     Map<String, String> entityToGold) {
        int found = 0;
        int linked = 0;
        int wrong = 0;
        int ambiguous = 0;
        int ambiguousWithTruth = 0;
        int unresolved = 0;
        List<String> wrongList = new ArrayList<>();
        List<String> keys = new ArrayList<>(gold.keySet());
        Map<String, String> systemEntity = new HashMap<>();
        for (String k : keys) {
            Mention m = sys.get(k);
            if (m == null) {
                continue;
            }
            found++;
            MentionLink l = cast.links().get(m.id());
            switch (l.status()) {
                case LINKED -> {
                    linked++;
                    systemEntity.put(k, l.entityId());
                    if (!gold.get(k).equals(entityToGold.get(l.entityId()))) {
                        wrong++;
                        wrongList.add(m.paragraphId() + " '" + m.text() + "' -> " + cast.label(l.entityId()));
                    }
                }
                case AMBIGUOUS -> {
                    ambiguous++;
                    for (String c : l.candidateIds()) {
                        if (gold.get(k).equals(entityToGold.get(c))) {
                            ambiguousWithTruth++;
                            break;
                        }
                    }
                }
                case UNRESOLVED -> unresolved++;
            }
        }
        long goldPairs = 0;
        long systemPairs = 0;
        long correctPairs = 0;
        for (int i = 0; i < keys.size(); i++) {
            for (int j = i + 1; j < keys.size(); j++) {
                boolean g = gold.get(keys.get(i)).equals(gold.get(keys.get(j)));
                String a = systemEntity.get(keys.get(i));
                String b = systemEntity.get(keys.get(j));
                boolean s = a != null && a.equals(b);
                goldPairs += g ? 1 : 0;
                systemPairs += s ? 1 : 0;
                correctPairs += g && s ? 1 : 0;
            }
        }
        Map<String, Object> m = Json.obj();
        m.put("goldMentions", gold.size());
        m.put("spanMatched", found);
        m.put("linked", linked);
        m.put("linkedToWrongCharacter", wrong);
        m.put("ambiguous", ambiguous);
        m.put("ambiguousIncludingTruth", ambiguousWithTruth);
        m.put("unresolved", unresolved);
        m.put("goldSamePersonPairs", goldPairs);
        m.put("systemSamePersonPairs", systemPairs);
        m.put("correctSamePersonPairs", correctPairs);
        m.put("wrongLinks", wrongList);
        return m;
    }

    private static Map<String, QuoteAttribution> quotesByContent(Cast cast) {
        Map<String, QuoteAttribution> out = new HashMap<>();
        for (QuoteAttribution q : cast.quotes()) {
            Citation c = q.content();
            out.put(c.paragraphId() + ":" + c.start() + "-" + c.end(), q);
        }
        return out;
    }

    private static Map<String, Object> scoreSpeakers(Book book, Cast cast, Map<String, Object> labels,
                                                     Map<String, String> entityToGold, Map<String, String> forced) {
        Map<String, QuoteAttribution> byContent = quotesByContent(cast);
        int gold = 0;
        int matched = 0;
        int correct = 0;
        int wrong = 0;
        int abstained = 0;
        int abstainedWithTruth = 0;
        int goldUnknown = 0;
        int goldUnknownAbstained = 0;
        int goldUnknownAttributed = 0;
        int inferredCorrect = 0;
        int inferredWrong = 0;
        List<String> wrongList = new ArrayList<>();
        for (Map<String, Object> q : Json.objects(labels, "quotes")) {
            gold++;
            String key = Anchor.fromJson(q).key(book);
            QuoteAttribution a = byContent.get(key);
            if (a == null) {
                continue;
            }
            matched++;
            String goldSpeaker = Json.str(q, "speaker", null);
            String speaker = forced != null ? forced.get(a.id())
                    : a.speakerStatus() == MentionLink.Status.LINKED ? a.speaker() : null;
            if (goldSpeaker == null) {
                goldUnknown++;
                if (speaker == null) {
                    goldUnknownAbstained++;
                } else {
                    goldUnknownAttributed++;
                    wrongList.add(key + " -> " + cast.label(speaker) + " (text does not establish a speaker)");
                }
                continue;
            }
            if (speaker == null) {
                abstained++;
                for (String c : a.candidates()) {
                    if (goldSpeaker.equals(entityToGold.get(c))) {
                        abstainedWithTruth++;
                        break;
                    }
                }
            } else if (goldSpeaker.equals(entityToGold.get(speaker))) {
                correct++;
                if (forced == null && a.inferred()) {
                    inferredCorrect++;
                }
            } else {
                wrong++;
                if (forced == null && a.inferred()) {
                    inferredWrong++;
                }
                wrongList.add(key + " -> " + cast.label(speaker) + " (gold " + goldSpeaker + ")");
            }
        }
        Map<String, Object> m = Json.obj();
        m.put("goldQuotes", gold);
        m.put("matchedQuotes", matched);
        m.put("correct", correct);
        m.put("wrong", wrong);
        m.put("abstained", abstained);
        m.put("abstainedIncludingTruth", abstainedWithTruth);
        m.put("goldUnknown", goldUnknown);
        m.put("goldUnknownAbstained", goldUnknownAbstained);
        m.put("goldUnknownAttributed", goldUnknownAttributed);
        if (forced == null) {
            m.put("inferredCorrect", inferredCorrect);
            m.put("inferredWrong", inferredWrong);
        }
        m.put("errors", wrongList);
        return m;
    }

    private static Map<String, Object> scoreAddressees(Book book, Cast cast, Map<String, Object> labels,
                                                       Map<String, String> entityToGold) {
        Map<String, QuoteAttribution> byContent = quotesByContent(cast);
        int tp = 0;
        int fp = 0;
        int fn = 0;
        for (Map<String, Object> q : Json.objects(labels, "quotes")) {
            if (!q.containsKey("addressees")) {
                continue;
            }
            Set<String> gold = new LinkedHashSet<>(Json.strings(q, "addressees"));
            QuoteAttribution a = byContent.get(Anchor.fromJson(q).key(book));
            Set<String> sys = new LinkedHashSet<>();
            if (a != null) {
                for (String e : a.addressees()) {
                    sys.add(entityToGold.getOrDefault(e, "?" + e));
                }
            }
            for (String s : sys) {
                if (gold.contains(s)) {
                    tp++;
                } else {
                    fp++;
                }
            }
            for (String g : gold) {
                if (!sys.contains(g)) {
                    fn++;
                }
            }
        }
        Map<String, Object> m = Json.obj();
        m.put("truePositive", tp);
        m.put("falsePositive", fp);
        m.put("falseNegative", fn);
        return m;
    }

    private static Map<String, Object> scoreHearers(Book book, Cast cast, Map<String, Object> labels,
                                                    Map<String, String> entityToGold) {
        Map<String, QuoteAttribution> byContent = quotesByContent(cast);
        int goldNot = 0;
        int notFound = 0;
        int violations = 0;
        int goldPossible = 0;
        int possibleFound = 0;
        for (Map<String, Object> q : Json.objects(labels, "quotes")) {
            QuoteAttribution a = byContent.get(Anchor.fromJson(q).key(book));
            if (a == null) {
                continue;
            }
            Set<String> sysPossible = new LinkedHashSet<>();
            for (String e : a.possibleHearers()) {
                sysPossible.add(entityToGold.get(e));
            }
            for (String e : a.addressees()) {
                sysPossible.add(entityToGold.get(e));
            }
            Set<String> sysNot = new LinkedHashSet<>();
            for (String e : a.notHearers()) {
                sysNot.add(entityToGold.get(e));
            }
            for (String g : Json.strings(q, "notHearers")) {
                goldNot++;
                if (sysNot.contains(g)) {
                    notFound++;
                }
                if (sysPossible.contains(g)) {
                    violations++;
                }
            }
            for (String g : Json.strings(q, "possibleHearers")) {
                goldPossible++;
                if (sysPossible.contains(g)) {
                    possibleFound++;
                }
            }
        }
        Map<String, Object> m = Json.obj();
        m.put("goldNotHearers", goldNot);
        m.put("notHearersFound", notFound);
        m.put("notHearersListedAsPossible", violations);
        m.put("goldPossibleHearers", goldPossible);
        m.put("possibleHearersFound", possibleFound);
        return m;
    }
}
