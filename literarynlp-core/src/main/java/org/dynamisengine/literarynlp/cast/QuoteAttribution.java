package org.dynamisengine.literarynlp.cast;

import java.util.List;
import java.util.Map;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.json.JsonWritable;
import org.dynamisengine.literarynlp.source.Citation;
import org.dynamisengine.literarynlp.source.Evidence;

/**
 * Who spoke (or wrote) a quotation, who it was addressed to, and who else could have heard it.
 *
 * @param id             stable id ({@code q:ch1.p3:1-25})
 * @param content        the text between the marks
 * @param depth          0 for dialogue, 1 for a quotation inside dialogue
 * @param mode           spoken or written
 * @param speakerStatus  linked, ambiguous or unknown
 * @param speaker        the speaker entity when linked
 * @param speakerBasis   rule that attributed the speaker
 * @param inferred       true when the speaker is inferred from position rather than stated in a tag
 * @param candidates     plausible speakers when ambiguous
 * @param evidence       cited reasons
 * @param reportedBy     for a nested quotation, the speaker of the enclosing quotation
 * @param addressees     explicit or inferred addressees
 * @param addresseeBasis rule for the addressees, or null
 * @param possibleHearers entities present in the scene, not known to have heard
 * @param notHearers     entities the text says did not hear, with evidence
 */
public record QuoteAttribution(String id, Citation content, int depth, Mode mode, MentionLink.Status speakerStatus,
                               String speaker, String speakerBasis, boolean inferred, List<String> candidates,
                               List<Evidence> evidence, String reportedBy, List<String> addressees,
                               String addresseeBasis, List<String> possibleHearers, List<String> notHearers)
        implements JsonWritable {

    /** Spoken or written. */
    public enum Mode {
        /** Spoken aloud. */
        SPOKEN,
        /** Written (a letter, a note, a ledger). */
        WRITTEN
    }

    /** Defensive copies. */
    public QuoteAttribution {
        candidates = List.copyOf(candidates);
        evidence = List.copyOf(evidence);
        addressees = List.copyOf(addressees);
        possibleHearers = List.copyOf(possibleHearers);
        notHearers = List.copyOf(notHearers);
    }

    @Override
    public Object toJson() {
        Map<String, Object> m = Json.obj();
        m.put("id", id);
        m.put("content", content.toJson());
        m.put("depth", depth);
        m.put("mode", mode.name());
        m.put("speakerStatus", speakerStatus.name());
        if (speaker != null) {
            m.put("speaker", speaker);
        }
        m.put("speakerBasis", speakerBasis);
        m.put("inferred", inferred);
        if (!candidates.isEmpty()) {
            m.put("candidates", candidates);
        }
        m.put("evidence", MentionLink.toJsonList(evidence));
        if (reportedBy != null) {
            m.put("reportedBy", reportedBy);
        }
        m.put("addressees", addressees);
        if (addresseeBasis != null) {
            m.put("addresseeBasis", addresseeBasis);
        }
        m.put("possibleHearers", possibleHearers);
        m.put("notHearers", notHearers);
        return m;
    }
}
