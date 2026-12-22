package org.dynamisengine.literarynlp.reading;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.dynamisengine.literarynlp.cast.IdentityView;
import org.dynamisengine.literarynlp.editorial.Setting;

/**
 * What the author knows and the reader does not: the setting and the author's decisions. Only the
 * retrospective view receives it. First-reading journals are computed without it, by construction:
 * {@link FirstReading} takes no author knowledge at all.
 *
 * @param setting            story bible
 * @param identities         same-person and different-person decisions
 * @param speakerCorrections quotation id to the entity the author says spoke it
 * @param mentionCorrections mention id to the entity the author says it refers to
 * @param resolutions        question id to the author's standing answer, for findings and intentional ambiguity
 * @param approvedSpellings  spellings approved through decisions, added to the setting's
 * @param approvedVariants   deliberate variant pairs approved through decisions
 */
public record AuthorKnowledge(Setting setting, List<IdentityView.Assertion> identities,
                              Map<String, String> speakerCorrections, Map<String, String> mentionCorrections,
                              Map<String, String> resolutions, Set<String> approvedSpellings,
                              List<List<String>> approvedVariants) {

    /** Defensive copies. */
    public AuthorKnowledge {
        identities = List.copyOf(identities);
        speakerCorrections = Collections.unmodifiableMap(new LinkedHashMap<>(speakerCorrections));
        mentionCorrections = Collections.unmodifiableMap(new LinkedHashMap<>(mentionCorrections));
        resolutions = Collections.unmodifiableMap(new LinkedHashMap<>(resolutions));
        approvedSpellings = Collections.unmodifiableSet(new LinkedHashSet<>(approvedSpellings));
        List<List<String>> v = new ArrayList<>();
        for (List<String> pair : approvedVariants) {
            v.add(List.copyOf(pair));
        }
        approvedVariants = List.copyOf(v);
    }

    /** Only a setting, no decisions. */
    public static AuthorKnowledge of(Setting setting) {
        return new AuthorKnowledge(setting, List.of(), Map.of(), Map.of(), Map.of(), Set.of(), List.of());
    }

    /** Nothing known. */
    public static AuthorKnowledge none() {
        return of(Setting.EMPTY);
    }

    /** The setting with decision-approved spellings and variants added. */
    public Setting effectiveSetting() {
        List<String> spellings = new ArrayList<>(setting.approvedSpellings());
        for (String s : approvedSpellings) {
            if (!spellings.contains(s)) {
                spellings.add(s);
            }
        }
        List<List<String>> variants = new ArrayList<>(setting.approvedVariants());
        variants.addAll(approvedVariants);
        return new Setting(setting.calendar(), setting.places(), setting.travel(), spellings, setting.approvedAliases(),
                variants);
    }
}
