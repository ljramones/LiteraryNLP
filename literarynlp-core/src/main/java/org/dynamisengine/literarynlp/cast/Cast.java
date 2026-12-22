package org.dynamisengine.literarynlp.cast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.json.JsonWritable;

/**
 * The cast of an analysed text: mentions, entities, mention links, quotation attributions and
 * identity proposals. Everything is derived from the analysed text alone.
 *
 * @param mode       the analysis mode
 * @param mentions   every mention in reading order
 * @param entities   entities in order of first mention
 * @param links      link of every mention, keyed by mention id
 * @param quotes     attributions of every quotation, in reading order
 * @param proposals  identity questions, never approved by the system
 */
public record Cast(CastAnalyzer.Mode mode, List<Mention> mentions, List<CastEntity> entities, Map<String, MentionLink> links,
                   List<QuoteAttribution> quotes, List<IdentityProposal> proposals) implements JsonWritable {

    /** Defensive copies. */
    public Cast {
        mentions = List.copyOf(mentions);
        entities = List.copyOf(entities);
        links = Collections.unmodifiableMap(new LinkedHashMap<>(links));
        quotes = List.copyOf(quotes);
        proposals = List.copyOf(proposals);
    }

    /** Looks up an entity. */
    public Optional<CastEntity> entity(String id) {
        for (CastEntity e : entities) {
            if (e.id().equals(id)) {
                return Optional.of(e);
            }
        }
        return Optional.empty();
    }

    /** Looks up a mention. */
    public Optional<Mention> mention(String id) {
        for (Mention m : mentions) {
            if (m.id().equals(id)) {
                return Optional.of(m);
            }
        }
        return Optional.empty();
    }

    /** Display label of an entity, or the id itself when unknown. */
    public String label(String entityId) {
        return entity(entityId).map(CastEntity::label).orElse(entityId);
    }

    @Override
    public Object toJson() {
        Map<String, Object> m = Json.obj();
        m.put("mode", mode.name());
        List<Object> ents = new ArrayList<>();
        for (CastEntity e : entities) {
            ents.add(e.toJson());
        }
        m.put("entities", ents);
        List<Object> ms = new ArrayList<>();
        for (Mention mention : mentions) {
            Map<String, Object> o = Json.obj();
            o.put("id", mention.id());
            o.put("paragraph", mention.paragraphId());
            o.put("utf16", List.of(mention.start(), mention.end()));
            o.put("text", mention.text());
            o.put("type", mention.type().name());
            MentionLink link = links.get(mention.id());
            if (link != null) {
                o.put("link", link.toJson());
            }
            ms.add(o);
        }
        m.put("mentions", ms);
        List<Object> qs = new ArrayList<>();
        for (QuoteAttribution q : quotes) {
            qs.add(q.toJson());
        }
        m.put("quotes", qs);
        List<Object> ps = new ArrayList<>();
        for (IdentityProposal p : proposals) {
            ps.add(p.toJson());
        }
        m.put("identityProposals", ps);
        return m;
    }
}
