package org.dynamisengine.literarynlp.reading;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.dynamisengine.literarynlp.analysis.Analysis;
import org.dynamisengine.literarynlp.cast.Cast;
import org.dynamisengine.literarynlp.cast.CastEntity;
import org.dynamisengine.literarynlp.cast.IdentityProposal;
import org.dynamisengine.literarynlp.cast.Mention;
import org.dynamisengine.literarynlp.cast.MentionLink;
import org.dynamisengine.literarynlp.cast.QuoteAttribution;
import org.dynamisengine.literarynlp.events.Event;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.json.JsonWritable;
import org.dynamisengine.literarynlp.source.Digests;

/**
 * What a first reading of the text up to a chapter boundary supports: who has appeared, open
 * identity questions, who spoke each line, what characters asserted, and the counts the analysis
 * used. It records analysis results only; it does not simulate a reader's feelings or predictions.
 *
 * @param chapters       number of chapters read
 * @param chapterId      id of the last chapter read
 * @param prefixRevision revision of the text read
 * @param content        the journal body
 * @param digest         sha256 of the compact JSON of {@code content}
 */
public record Journal(int chapters, String chapterId, String prefixRevision, Map<String, Object> content, String digest)
        implements JsonWritable {

    /** Schema of the JSON form. */
    public static final String SCHEMA = "literarynlp.journal.v1";

    /** Keeps the body read-only, so a journal cannot drift from its digest. */
    public Journal {
        content = org.dynamisengine.literarynlp.json.Json.frozen(content);
    }

    /** Builds a journal from the analysis of a prefix. */
    public static Journal of(int chapters, Analysis a) {
        Cast cast = a.cast();
        Map<String, Object> c = Json.obj();
        c.put("documentId", a.book().documentId());
        c.put("chapters", chapters);
        c.put("chapterId", a.book().chapters().getLast().id());
        c.put("prefixRevision", a.book().revision());
        List<Object> ents = new ArrayList<>();
        for (CastEntity e : cast.entities()) {
            Map<String, Object> m = Json.obj();
            m.put("id", e.id());
            m.put("label", e.label());
            m.put("origin", e.origin().name());
            m.put("gender", e.gender().name());
            m.put("mentions", e.mentionIds().size());
            ents.add(m);
        }
        c.put("cast", ents);
        List<Object> names = new ArrayList<>();
        for (Mention mention : cast.mentions()) {
            if (mention.type() == Mention.Type.PRONOUN) {
                continue;
            }
            MentionLink l = cast.links().get(mention.id());
            Map<String, Object> m = Json.obj();
            m.put("mention", mention.id());
            m.put("text", mention.text());
            m.put("status", l.status().name());
            if (l.entityId() != null) {
                m.put("entity", l.entityId());
            }
            if (l.status() != MentionLink.Status.LINKED) {
                m.put("candidates", l.candidateIds());
            }
            m.put("basis", l.basis());
            names.add(m);
        }
        c.put("names", names);
        List<Object> speakers = new ArrayList<>();
        for (QuoteAttribution q : cast.quotes()) {
            Map<String, Object> m = Json.obj();
            m.put("quote", q.id());
            m.put("text", q.content().text());
            m.put("status", q.speakerStatus().name());
            if (q.speaker() != null) {
                m.put("speaker", q.speaker());
            }
            if (!q.candidates().isEmpty()) {
                m.put("candidates", q.candidates());
            }
            m.put("basis", q.speakerBasis());
            m.put("inferred", q.inferred());
            speakers.add(m);
        }
        c.put("speakers", speakers);
        List<Object> props = new ArrayList<>();
        for (IdentityProposal p : cast.proposals()) {
            Map<String, Object> m = Json.obj();
            m.put("id", p.id());
            m.put("a", p.a());
            m.put("b", p.b());
            m.put("polarity", p.polarity().name());
            m.put("basis", p.basis().name());
            m.put("status", p.status());
            props.add(m);
        }
        c.put("identityQuestions", props);
        List<Object> beliefs = new ArrayList<>();
        for (Event e : a.events()) {
            if (e.stance() != Event.Stance.ASSERTED_BY_CHARACTER && e.polarity() != Event.Polarity.NEGATIVE
                    && e.stance() != Event.Stance.REPORTED && e.stance() != Event.Stance.HEARSAY) {
                continue;
            }
            Map<String, Object> m = Json.obj();
            m.put("event", e.id());
            m.put("predicate", e.predicate());
            if (e.subject() != null) {
                m.put("subject", e.subject());
            }
            m.put("polarity", e.polarity().name());
            m.put("stance", e.stance().name());
            m.put("source", e.source());
            m.put("text", e.sentence().text());
            beliefs.add(m);
        }
        c.put("statements", beliefs);
        c.put("statistics", a.statistics());
        String digest = Digests.sha256(Json.write(c));
        return new Journal(chapters, a.book().chapters().getLast().id(), a.book().revision(), c, digest);
    }

    @Override
    public Object toJson() {
        Map<String, Object> m = Json.obj();
        m.put("schema", SCHEMA);
        m.put("chapters", chapters);
        m.put("chapterId", chapterId);
        m.put("prefixRevision", prefixRevision);
        m.put("digest", digest);
        m.put("content", content);
        return m;
    }
}
