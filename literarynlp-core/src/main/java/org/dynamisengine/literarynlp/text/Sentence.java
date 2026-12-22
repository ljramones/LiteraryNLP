package org.dynamisengine.literarynlp.text;

/**
 * A sentence within one paragraph. Sentences never cross paragraphs.
 *
 * @param index      position within the paragraph
 * @param start      UTF-16 start of the first token
 * @param end        UTF-16 end of the last token
 * @param tokenStart index of the first token, inclusive
 * @param tokenEnd   index after the last token, exclusive
 */
public record Sentence(int index, int start, int end, int tokenStart, int tokenEnd) {
}
