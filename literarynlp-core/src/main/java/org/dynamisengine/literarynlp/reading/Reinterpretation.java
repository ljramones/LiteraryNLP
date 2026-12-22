package org.dynamisengine.literarynlp.reading;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.json.JsonWritable;
import org.dynamisengine.literarynlp.source.Evidence;

/**
 * A difference between what the first reading supported at some chapter boundary and what the
 * retrospective view supports. Reinterpretations are stored apart from journals; a journal is never
 * rewritten.
 *
 * @param id            stable id from the kind and subject
 * @param kind          what changed
 * @param subject       the quotation, mention or entity whose reading changed
 * @param chapters      chapter boundaries (1-based counts) whose journals hold the earlier reading
 * @param firstReading  the earlier reading, in words
 * @param retrospective the later reading, in words
 * @param cause         TEXT (a later passage), SETTING (the story bible) or AUTHOR (a decision)
 * @param causeRef      the passage locator or decision id behind the change
 * @param evidence      cited passages: the subject and the cause
 */
public record Reinterpretation(String id, Kind kind, String subject, List<Integer> chapters, String firstReading,
                               String retrospective, String cause, String causeRef, List<Evidence> evidence)
        implements JsonWritable {

    /** What changed. */
    public enum Kind {
        /** A character known under one description turns out to be someone named elsewhere. */
        IDENTITY_REVEALED,
        /** Two characters the first reading kept apart are the same person. */
        IDENTITY_MERGED,
        /** Two characters the first reading treated as one, or as possibly one, are different. */
        IDENTITY_SEPARATED,
        /** A speaker the first reading could not decide is now decided. */
        SPEAKER_RESOLVED,
        /** A speaker the first reading named is now someone else. */
        SPEAKER_CORRECTED,
        /** A speaker is the same mention but now known under another identity. */
        SPEAKER_IDENTIFIED,
        /** An ambiguous name is now resolved. */
        MENTION_RESOLVED,
        /** A linked mention now refers to someone else. */
        MENTION_CORRECTED
    }

    /** Defensive copies. */
    public Reinterpretation {
        chapters = List.copyOf(chapters);
        evidence = List.copyOf(evidence);
    }

    @Override
    public Object toJson() {
        Map<String, Object> m = Json.obj();
        m.put("id", id);
        m.put("kind", kind.name());
        m.put("subject", subject);
        m.put("chapters", chapters);
        m.put("firstReading", firstReading);
        m.put("retrospective", retrospective);
        m.put("cause", cause);
        m.put("causeRef", causeRef);
        List<Object> ev = new ArrayList<>();
        for (Evidence e : evidence) {
            ev.add(e.toJson());
        }
        m.put("evidence", ev);
        return m;
    }
}
