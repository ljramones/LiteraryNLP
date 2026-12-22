package org.dynamisengine.literarynlp.text;

/**
 * A linguistic word or punctuation token. Offsets are UTF-16, half-open, relative to the paragraph.
 * Tokens are document offsets made readable; they are unrelated to a language model's subword
 * tokens (see the {@code budget} package for those).
 *
 * @param index position within the paragraph's token list
 * @param start UTF-16 start, inclusive
 * @param end   UTF-16 end, exclusive
 * @param text  exact text of the token
 * @param kind  token class
 */
public record Token(int index, int start, int end, String text, Kind kind) {
    /** Token classes. */
    public enum Kind {
        /** Letters, possibly with internal apostrophes or hyphens, or a clitic such as {@code 's}. */
        WORD,
        /** Digits, possibly with a decimal point or thousands separators. */
        NUMBER,
        /** An abbreviation or initial that keeps its full stop ("Mr.", "p.m.", "J."). */
        ABBREVIATION,
        /** A run of Han, Hiragana or Katakana characters. */
        CJK,
        /** A quotation mark or a free-standing apostrophe. */
        QUOTE,
        /** An em dash, en dash or double hyphen. */
        DASH,
        /** Three or more full stops, or the ellipsis character. */
        ELLIPSIS,
        /** Other punctuation. */
        PUNCT,
        /** Emoji and other symbols, with any attached modifiers. */
        SYMBOL
    }

    /** True for words, numbers, abbreviations and CJK runs. */
    public boolean isWordLike() {
        return kind == Kind.WORD || kind == Kind.NUMBER || kind == Kind.ABBREVIATION || kind == Kind.CJK;
    }

    /** True when the first character is an upper-case letter. */
    public boolean isCapitalised() {
        if (text.isEmpty()) {
            return false;
        }
        int cp = text.codePointAt(0);
        return Character.isUpperCase(cp) || Character.isTitleCase(cp);
    }

    /** True when the first character is a lower-case letter. */
    public boolean isLowerCase() {
        return !text.isEmpty() && Character.isLowerCase(text.codePointAt(0));
    }

    /** Lower-cased lexicon key. */
    public String key() {
        return Lexicon.key(text);
    }
}
