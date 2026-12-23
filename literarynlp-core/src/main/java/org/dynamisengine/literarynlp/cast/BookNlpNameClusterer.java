/*
 * Portions derived from Python BookNLP, Copyright (c) 2021 David Bamman, under the MIT License. The full
 * notice is in licenses/booknlp-MIT.txt at the repository root and META-INF/licenses/booknlp-MIT.txt in
 * the jar. The rest of LiteraryNLP is under the Apache License, Version 2.0.
 */
package org.dynamisengine.literarynlp.cast;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A port of the name clustering in Python BookNLP ({@code booknlp/english/name_coref.py}, functions
 * {@code name_cluster}, {@code get_variants}, {@code cluster} and {@code calc_overlap}, git revision
 * 3d900fc, MIT licence, Copyright (c) 2021 David Bamman). It is kept for comparison as the
 * "BookNLP-faithful" mode.
 *
 * <p>Steps, as in the original: count every distinct name in the analysed text; drop names whose
 * token set is a strict subset of another name's; index every ordered sub-sequence of the remaining
 * names (an honorific is never a variant on its own); assign each mention to the candidate name with
 * the highest {@code count + position of its last assigned mention}, which makes recency decisive;
 * finally merge clusters whose mention strings overlap by more than 90 percent.
 *
 * <p>Deliberate differences: the nickname dictionary ({@code aliases.txt}) is not used because its
 * provenance is undocumented; names are lower-cased and NFC-normalised; and the honorific mapping is
 * the original's ({@code mister/mr/master} to {@code mr.}, {@code miss/ms/missus/mistress} to
 * {@code miss}, {@code mrs} to {@code mrs.}).
 */
public final class BookNlpNameClusterer {
    private static final Map<String, String> HONORIFICS = honorifics();
    /** The original's honorific set, excluded as unigram variants ({@code name_coref.py:15}). */
    private static final Set<String> UNIGRAM_EXCLUDED = Set.of("mr", "mr.", "mrs", "mrs.", "miss", "uncle", "aunt",
            "lady", "lord", "monsieur", "master", "mistress");

    private BookNlpNameClusterer() {
    }

    private static Map<String, String> honorifics() {
        Map<String, String> m = new HashMap<>();
        for (String s : new String[] {"mister", "mr.", "mr", "mistah", "mastah", "master"}) {
            m.put(s, "mr.");
        }
        for (String s : new String[] {"miss", "ms.", "ms", "missus", "mistress"}) {
            m.put(s, "miss");
        }
        m.put("mrs.", "mrs.");
        m.put("mrs", "mrs.");
        return Map.copyOf(m);
    }

    /** Name tokens of a mention as BookNLP builds them: mapped honorific plus capitalised name words. */
    public static List<String> nameTokens(Mention m) {
        List<String> out = new ArrayList<>();
        if (m.honorific() != null) {
            String h = NameKeys.normalize(m.honorific());
            out.add(HONORIFICS.getOrDefault(h, h));
        }
        for (String part : m.nameParts()) {
            out.add(NameKeys.normalize(part));
        }
        return out;
    }

    /**
     * Clusters proper-name mentions.
     *
     * @param names proper-name mentions in reading order
     * @return cluster number per mention id; mentions that could not be assigned are absent
     */
    public static Map<String, Integer> cluster(List<Mention> names) {
        List<List<String>> entities = new ArrayList<>();
        for (Mention m : names) {
            entities.add(nameTokens(m));
        }
        Map<String, Integer> uniq = new LinkedHashMap<>();
        for (List<String> e : entities) {
            if (e.size() < 10 && !e.isEmpty()) {
                uniq.merge(String.join(" ", e), 1, Integer::sum);
            }
        }
        Set<String> subsets = new HashSet<>();
        for (String name1 : uniq.keySet()) {
            Set<String> set1 = new HashSet<>(List.of(name1.split(" ")));
            for (String name2 : uniq.keySet()) {
                if (name1.equals(name2)) {
                    continue;
                }
                Set<String> set2 = new HashSet<>(List.of(name2.split(" ")));
                if (set1.equals(set2)) {
                    continue;
                }
                if (set1.containsAll(set2)) {
                    subsets.add(name2);
                }
            }
        }
        Map<String, List<String>> index = new LinkedHashMap<>();
        for (String name : uniq.keySet()) {
            if (subsets.contains(name)) {
                continue;
            }
            for (String v : variants(List.of(name.split(" ")))) {
                index.computeIfAbsent(v, k -> new ArrayList<>()).add(name);
            }
        }
        Map<String, Integer> charIds = new HashMap<>();
        Map<String, Integer> lastSeen = new HashMap<>();
        int maxId = 1;
        int[] refs = new int[names.size()];
        for (int i = 0; i < names.size(); i++) {
            String name = String.join(" ", entities.get(i));
            String top = null;
            int maxScore = 0;
            for (String entity : index.getOrDefault(name, List.of())) {
                int score = uniq.get(entity) + lastSeen.getOrDefault(entity, 0);
                if (score > maxScore) {
                    maxScore = score;
                    top = entity;
                }
            }
            if (top == null) {
                refs[i] = -1;
                continue;
            }
            lastSeen.put(top, i);
            Integer id = charIds.get(top);
            if (id == null) {
                id = maxId++;
                charIds.put(top, id);
            }
            refs[i] = id;
        }
        mergeOverlapping(entities, refs);
        Map<String, Integer> out = new LinkedHashMap<>();
        for (int i = 0; i < names.size(); i++) {
            if (refs[i] > 0) {
                out.put(names.get(i).id(), refs[i]);
            }
        }
        return out;
    }

    private static void mergeOverlapping(List<List<String>> entities, int[] refs) {
        Map<Integer, Map<String, Integer>> clusters = new LinkedHashMap<>();
        for (int i = 0; i < refs.length; i++) {
            if (refs[i] > 0) {
                clusters.computeIfAbsent(refs[i], k -> new LinkedHashMap<>()).merge(String.join(" ", entities.get(i)), 1, Integer::sum);
            }
        }
        List<Integer> ids = new ArrayList<>(clusters.keySet());
        for (int ref : ids) {
            for (int ref2 : ids) {
                if (ref == ref2 || clusters.get(ref) == null || clusters.get(ref2) == null) {
                    continue;
                }
                int sum1 = sum(clusters.get(ref));
                int sum2 = sum(clusters.get(ref2));
                int big = sum2 > sum1 ? ref2 : ref;
                int small = sum2 > sum1 ? ref : ref2;
                Map<String, Integer> smallC = clusters.get(small);
                Map<String, Integer> bigC = clusters.get(big);
                int overlap = 0;
                for (Map.Entry<String, Integer> e : smallC.entrySet()) {
                    if (bigC.containsKey(e.getKey())) {
                        overlap += e.getValue();
                    }
                }
                if ((double) overlap / sum(smallC) > 0.9) {
                    for (Map.Entry<String, Integer> e : smallC.entrySet()) {
                        bigC.merge(e.getKey(), e.getValue(), Integer::sum);
                    }
                    for (int k = 0; k < refs.length; k++) {
                        if (refs[k] == small) {
                            refs[k] = big;
                        }
                    }
                    clusters.put(small, null);
                }
            }
        }
    }

    private static int sum(Map<String, Integer> m) {
        int s = 0;
        for (int v : m.values()) {
            s += v;
        }
        return s;
    }

    /** Every ordered sub-sequence of up to seven parts; honorifics are not unigram variants. */
    static Set<String> variants(List<String> parts) {
        Set<String> out = new HashSet<>();
        int n = Math.min(parts.size(), 16);
        for (int mask = 1; mask < (1 << n); mask++) {
            int bits = Integer.bitCount(mask);
            if (bits > 7) {
                continue;
            }
            List<String> pick = new ArrayList<>();
            for (int k = 0; k < n; k++) {
                if ((mask & (1 << k)) != 0) {
                    pick.add(parts.get(k));
                }
            }
            if (bits == 1 && UNIGRAM_EXCLUDED.contains(pick.getFirst())) {
                continue;
            }
            out.add(String.join(" ", pick));
        }
        return out;
    }
}
