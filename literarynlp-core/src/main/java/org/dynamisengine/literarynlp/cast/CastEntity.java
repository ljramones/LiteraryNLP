package org.dynamisengine.literarynlp.cast;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.json.JsonWritable;
import org.dynamisengine.literarynlp.source.Citation;
import org.dynamisengine.literarynlp.source.Evidence;
import org.dynamisengine.literarynlp.text.Lexicon;

/**
 * A person or individual animal as the analysed text presents it. Two entities are never merged by
 * the system; a possible identity between them is an {@link IdentityProposal}.
 *
 * @param id             stable id derived from the first mention ({@code e:ch1.p2:0-10}); appending text never changes it
 * @param label          display name: the longest name, else the first description
 * @param origin         how the entity was introduced
 * @param kind           person, animal or not determined
 * @param gender         pronoun agreement the text itself shows for this entity (its own "he" or "she"), or
 *                       {@code UNKNOWN} when absent or conflicting. Never derived from names, titles, spellings,
 *                       occupations, kinship or other nouns (F3, LIT-002A). Optional in meaning: most entities are
 *                       {@code UNKNOWN}. Kept under its 0.1.0 name for compatibility
 * @param firstMention   citation of the first mention
 * @param mentionIds     linked mentions in reading order
 * @param names          distinct name forms used for it
 * @param genderEvidence the cited pronoun uses behind {@code gender} (rule {@code PRONOUN_AGREEMENT})
 * @param relation       for a relational entity ("Edith's brother"), the relation noun; otherwise null
 * @param relatedTo      for a relational entity, the entity it is related to; otherwise null
 */
public record CastEntity(String id, String label, Origin origin, Mention.Kind kind, Lexicon.Gender gender,
                         Citation firstMention, List<String> mentionIds, List<String> names,
                         List<Evidence> genderEvidence, String relation, String relatedTo) implements JsonWritable {

    /** How an entity entered the cast. */
    public enum Origin {
        /** Introduced by a proper name. */
        NAMED,
        /** A name with a distinguishing epithet kept apart from a fuller name ("young Kenji"). */
        EPITHET,
        /** Introduced by a description ("the ferryman", "a stranger"). */
        DESCRIBED,
        /** Defined by a relation to another entity ("my brother", "Father"). */
        RELATIONAL
    }

    /** Defensive copies. */
    public CastEntity {
        mentionIds = List.copyOf(mentionIds);
        names = List.copyOf(names);
        genderEvidence = List.copyOf(genderEvidence);
    }

    @Override
    public Object toJson() {
        Map<String, Object> m = Json.obj();
        m.put("id", id);
        m.put("label", label);
        m.put("origin", origin.name());
        m.put("kind", kind.name());
        m.put("gender", gender.name());
        m.put("firstMention", firstMention.toJson());
        m.put("mentions", mentionIds);
        m.put("names", names);
        List<Object> ev = new ArrayList<>();
        for (Evidence e : genderEvidence) {
            ev.add(e.toJson());
        }
        m.put("genderEvidence", ev);
        if (relation != null) {
            m.put("relation", relation);
            m.put("relatedTo", relatedTo);
        }
        return m;
    }
}
