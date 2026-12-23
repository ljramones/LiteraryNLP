package org.dynamisengine.literarynlp.cast;

import java.util.List;
import org.dynamisengine.literarynlp.text.Lexicon;

/**
 * A span that may refer to a person or an individual animal.
 *
 * @param id              stable identifier derived from the paragraph and offset ({@code m:ch1.p2:14})
 * @param paragraphId     paragraph identifier
 * @param paragraphIndex  position of the paragraph in the analysed book
 * @param sentence        sentence index within the paragraph
 * @param tokenStart      first token, inclusive
 * @param tokenEnd        last token, exclusive
 * @param start           UTF-16 start in the paragraph
 * @param end             UTF-16 end in the paragraph
 * @param text            exact text
 * @param type            mention type
 * @param kind            person, animal or unknown
 * @param gender          agreement class of a pronoun mention; {@code UNKNOWN} for names, titles and nouns (F3)
 * @param honorific       title before a name ("Mr.", "Captain"), or null
 * @param nameParts       name words without the title, for proper and title mentions
 * @param modifier        a distinguishing lower-case modifier before a name ("young", "other"), or null
 * @param head            head noun of a nominal or title, or the pronoun, lower-cased
 * @param possessor       possessive word of a relational nominal ("my", "her", "Edith"), or null
 * @param quoteIndex      innermost quotation containing the mention, or -1 for narration
 * @param quoteDepth      0 in narration, 1 in dialogue, 2 in quotation inside dialogue
 * @param sentenceInitial whether the mention opens its sentence (or its quotation)
 * @param subjectLike     whether the mention looks like the subject of the following verb
 */
public record Mention(String id, String paragraphId, int paragraphIndex, int sentence, int tokenStart, int tokenEnd,
                      int start, int end, String text, Type type, Kind kind, Lexicon.Gender gender, String honorific,
                      List<String> nameParts, String modifier, String head, String possessor, int quoteIndex,
                      int quoteDepth, boolean sentenceInitial, boolean subjectLike) {

    /** Mention types. */
    public enum Type {
        /** A proper name, optionally with a title: "Mara", "Mr. Hale", "Old Crow". */
        PROPER,
        /** A title or kinship word used as a name: "Father", "the Admiral". */
        TITLE,
        /** A description: "the ferryman", "her brother", "the grey mare". */
        NOMINAL,
        /** A personal pronoun. */
        PRONOUN
    }

    /** What the mention denotes, as far as the mention alone shows. */
    public enum Kind {
        /** A person. */
        PERSON,
        /** An individual animal. */
        ANIMAL,
        /** Not determined by the mention alone (most proper names). */
        UNKNOWN
    }

    /** Defensive copy. */
    public Mention {
        nameParts = List.copyOf(nameParts);
    }

    /** Name form used for identity matching: title plus name words, or the text for other types. */
    public String form() {
        if (type == Type.PROPER) {
            String parts = String.join(" ", nameParts);
            return honorific == null ? parts : honorific + " " + parts;
        }
        return text;
    }

    /** True when inside dialogue or quotation. */
    public boolean inQuote() {
        return quoteIndex >= 0;
    }
}
