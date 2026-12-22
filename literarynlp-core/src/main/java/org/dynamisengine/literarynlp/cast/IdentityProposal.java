package org.dynamisengine.literarynlp.cast;

import java.util.List;
import java.util.Map;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.json.JsonWritable;
import org.dynamisengine.literarynlp.source.Evidence;

/**
 * A question of whether two entities are the same individual. The system only proposes; it never
 * confirms. Text-asserted identities ("He was Tomas Hale") are applied in the retrospective reading
 * only, and remain open to the author's correction.
 *
 * @param id       deterministic id {@code same:<a>|<b>} from the two entity ids (whatever the polarity)
 * @param a        first entity, the earlier introduced
 * @param b        second entity
 * @param polarity whether the text suggests the same or different individuals
 * @param basis    why the question arises; when several apply, the strongest in declaration order
 * @param evidence cited reasons, both for and against
 */
public record IdentityProposal(String id, String a, String b, Polarity polarity, Basis basis, List<Evidence> evidence)
        implements JsonWritable {

    /** Same or different. */
    public enum Polarity {
        /** The two may be one individual. */
        SAME,
        /** The text distinguishes them. */
        DIFFERENT
    }

    /** Why the question arises. */
    public enum Basis {
        /** The narrator states the identity ("He was Tomas Hale"). */
        TEXT_ASSERTED,
        /** The text distinguishes two individuals ("the other Kenji"). */
        TEXT_DISTINGUISHED,
        /** A character states it, so it may be wrong ("calls him Old Crow"). */
        CHARACTER_ASSERTED,
        /** Two spellings of a name differ by a small edit. */
        SPELLING_VARIANT,
        /** They share a name part but the text keeps them apart, or cannot tell. */
        SHARED_NAME,
        /** A relation description and a name may be the same person ("my brother" and Tomas). */
        RELATIONAL
    }

    /** Defensive copy. */
    public IdentityProposal {
        evidence = List.copyOf(evidence);
    }

    /** Proposals are never approved by the system; this is always {@code PROPOSED}. */
    public String status() {
        return "PROPOSED";
    }

    @Override
    public Object toJson() {
        Map<String, Object> m = Json.obj();
        m.put("id", id);
        m.put("a", a);
        m.put("b", b);
        m.put("polarity", polarity.name());
        m.put("basis", basis.name());
        m.put("status", status());
        m.put("evidence", MentionLink.toJsonList(evidence));
        return m;
    }
}
