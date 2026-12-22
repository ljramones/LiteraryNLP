package org.dynamisengine.literarynlp.text;

import java.util.ArrayList;
import java.util.List;

/**
 * Pairs quotation marks into dialogue and nested quotations.
 *
 * <p>The primary style (double or single marks for dialogue) is chosen from the text being analysed
 * only, so a prefix of a book is never influenced by its later chapters. The other mark type is
 * treated as nested quotation inside dialogue. A right single mark (U+2019) or straight apostrophe
 * is a closing mark only when its neighbours make that likely (after punctuation, before
 * punctuation or the end); after a plural noun and before a word it is read as an apostrophe.
 * A quotation still open at the end of a paragraph is reported unclosed, and as continuing when the
 * next paragraph opens with a quotation mark (the convention for multi-paragraph speech).
 */
public final class QuoteDetector {
    private QuoteDetector() {
    }

    /** Dialogue quotation style. */
    public enum Style {
        /** Dialogue in double marks, nested quotation in single marks (common US style). */
        DOUBLE,
        /** Dialogue in single marks, nested quotation in double marks (common UK style). */
        SINGLE
    }

    /** Role a quote-class token plays after pairing. */
    public enum Role {
        /** Not a quotation mark (or not a quote-class token). */
        NONE,
        /** Opens a quotation. */
        OPEN,
        /** Closes a quotation. */
        CLOSE,
        /** An apostrophe, not a quotation mark. */
        APOSTROPHE
    }

    /**
     * Result for one paragraph.
     *
     * @param quotes quotations in order of opening
     * @param roles  role of every token
     * @param stray  number of closing marks with nothing to close
     */
    public record Result(List<QuoteSpan> quotes, Role[] roles, int stray) {
    }

    /** Chooses the dialogue style from token counts over the analysed paragraphs. */
    public static Style chooseStyle(List<List<Token>> paragraphs) {
        int doubles = 0;
        int singleOpens = 0;
        for (List<Token> tokens : paragraphs) {
            for (int i = 0; i < tokens.size(); i++) {
                Token t = tokens.get(i);
                if (t.kind() != Token.Kind.QUOTE) {
                    continue;
                }
                int c = t.text().codePointAt(0);
                if (c == '"' || c == 0x201C || c == 0x201D || c == 0x201E) {
                    doubles++;
                } else if (c == 0x2018 || c == 0x201A) {
                    singleOpens++;
                } else if (c == '\'' && plausibleOpener(tokens, i)) {
                    singleOpens++;
                }
            }
        }
        if (doubles >= 2 && doubles >= singleOpens) {
            return Style.DOUBLE;
        }
        return singleOpens > 0 ? Style.SINGLE : Style.DOUBLE;
    }

    /**
     * Pairs the marks of one paragraph.
     *
     * @param text               paragraph text
     * @param tokens             its tokens
     * @param style              dialogue style
     * @param continuesPrevious  whether the previous paragraph left dialogue open and this one opens with a mark
     * @param nextOpensWithQuote whether the next paragraph's first token opens dialogue
     */
    public static Result detect(String text, List<Token> tokens, Style style, boolean continuesPrevious,
                                boolean nextOpensWithQuote) {
        Role[] roles = new Role[tokens.size()];
        java.util.Arrays.fill(roles, Role.NONE);
        List<Builder> built = new ArrayList<>();
        List<Builder> stack = new ArrayList<>();
        int stray = 0;
        for (int i = 0; i < tokens.size(); i++) {
            Token t = tokens.get(i);
            if (t.kind() != Token.Kind.QUOTE) {
                continue;
            }
            int c = t.text().codePointAt(0);
            boolean apostropheLike = c == '\'' || c == 0x2019;
            Builder top = stack.isEmpty() ? null : stack.getLast();
            boolean primaryOpenOnStack = !stack.isEmpty();
            if (isPrimaryOpen(c, style) || (isPrimaryToggle(c, style) && !primaryOpenOnStack && plausibleOpener(tokens, i))) {
                if (primaryOpenOnStack) {
                    // A new dialogue mark while dialogue is open: close what was open as unclosed.
                    int endAt = i > 0 ? tokens.get(i - 1).end() : t.start();
                    while (!stack.isEmpty()) {
                        Builder b = stack.removeLast();
                        b.end = endAt;
                        b.contentEnd = endAt;
                    }
                }
                Builder b = new Builder(built.size(), 0, -1, i, t.start(), t.end());
                built.add(b);
                stack.add(b);
                roles[i] = Role.OPEN;
            } else if (primaryOpenOnStack && (isPrimaryClose(c, style) || isPrimaryToggle(c, style))
                    && !(top.depth > 0 && (isSecondaryClose(c, style) || isSecondaryToggle(c, style)))) {
                if (apostropheLike && !closingLikely(tokens, i)) {
                    roles[i] = Role.APOSTROPHE;
                    continue;
                }
                while (stack.size() > 1) {
                    Builder nested = stack.removeLast();
                    nested.end = t.start();
                    nested.contentEnd = t.start();
                }
                Builder b = stack.removeLast();
                b.close(i, t);
                roles[i] = Role.CLOSE;
            } else if (primaryOpenOnStack && (isSecondaryOpen(c, style)
                    || (isSecondaryToggle(c, style) && top.depth == 0 && plausibleOpener(tokens, i)))) {
                Builder b = new Builder(built.size(), stack.size(), top.index, i, t.start(), t.end());
                built.add(b);
                stack.add(b);
                roles[i] = Role.OPEN;
            } else if (primaryOpenOnStack && top.depth > 0 && (isSecondaryClose(c, style) || isSecondaryToggle(c, style))) {
                if (apostropheLike && !closingLikely(tokens, i)) {
                    roles[i] = Role.APOSTROPHE;
                    continue;
                }
                Builder b = stack.removeLast();
                b.close(i, t);
                roles[i] = Role.CLOSE;
            } else if (apostropheLike) {
                roles[i] = Role.APOSTROPHE;
            } else {
                stray++;
            }
        }
        int textEnd = tokens.isEmpty() ? text.length() : tokens.getLast().end();
        for (Builder b : stack) {
            b.end = textEnd;
            b.contentEnd = textEnd;
            b.continuesNext = b.depth == 0 && nextOpensWithQuote;
        }
        List<QuoteSpan> out = new ArrayList<>();
        for (Builder b : built) {
            boolean continues = continuesPrevious && b.index == 0 && b.openToken == firstNonSpaceToken(tokens);
            out.add(new QuoteSpan(b.index, b.depth, b.parent, b.openToken, b.closeToken, b.start, b.end,
                    b.contentStart, b.contentEnd, b.closeToken >= 0, continues, b.continuesNext));
        }
        return new Result(out, roles, stray);
    }

    /** True when the first token of a paragraph opens dialogue in the given style. */
    public static boolean opensWithQuote(List<Token> tokens, Style style) {
        if (tokens.isEmpty() || tokens.getFirst().kind() != Token.Kind.QUOTE) {
            return false;
        }
        int c = tokens.getFirst().text().codePointAt(0);
        return isPrimaryOpen(c, style) || (isPrimaryToggle(c, style) && plausibleOpener(tokens, 0));
    }

    private static int firstNonSpaceToken(List<Token> tokens) {
        return tokens.isEmpty() ? -1 : 0;
    }

    private static boolean isPrimaryOpen(int c, Style style) {
        return style == Style.DOUBLE
                ? c == 0x201C || c == 0x201E || c == 0x201F || c == 0x00AB || c == 0x300C
                : c == 0x2018 || c == 0x201A || c == 0x201B;
    }

    private static boolean isPrimaryClose(int c, Style style) {
        return style == Style.DOUBLE ? c == 0x201D || c == 0x00BB || c == 0x300D : c == 0x2019;
    }

    private static boolean isPrimaryToggle(int c, Style style) {
        return style == Style.DOUBLE ? c == '"' : c == '\'';
    }

    private static boolean isSecondaryOpen(int c, Style style) {
        return style == Style.DOUBLE
                ? c == 0x2018 || c == 0x201A || c == 0x201B || c == 0x300E
                : c == 0x201C || c == 0x201E || c == 0x201F || c == 0x00AB || c == 0x300C;
    }

    private static boolean isSecondaryClose(int c, Style style) {
        return style == Style.DOUBLE ? c == 0x2019 || c == 0x300F : c == 0x201D || c == 0x00BB || c == 0x300D;
    }

    private static boolean isSecondaryToggle(int c, Style style) {
        return style == Style.DOUBLE ? c == '\'' : c == '"';
    }

    /** A mark opens when nothing word-like is glued to its left and a word follows directly. */
    private static boolean plausibleOpener(List<Token> tokens, int i) {
        Token t = tokens.get(i);
        if (i > 0) {
            Token prev = tokens.get(i - 1);
            if (prev.end() == t.start() && prev.isWordLike()) {
                return false;
            }
        }
        if (i + 1 >= tokens.size()) {
            return false;
        }
        Token next = tokens.get(i + 1);
        return next.start() == t.end() && next.kind() != Token.Kind.QUOTE;
    }

    /** Whether an apostrophe-shaped mark at {@code i} closes a quotation rather than marking possession. */
    private static boolean closingLikely(List<Token> tokens, int i) {
        Token t = tokens.get(i);
        Token prev = i > 0 ? tokens.get(i - 1) : null;
        Token next = i + 1 < tokens.size() ? tokens.get(i + 1) : null;
        if (prev != null && (prev.kind() == Token.Kind.PUNCT || prev.kind() == Token.Kind.DASH
                || prev.kind() == Token.Kind.ELLIPSIS || prev.kind() == Token.Kind.QUOTE)) {
            return true;
        }
        if (next == null || next.kind() == Token.Kind.QUOTE || next.kind() == Token.Kind.PUNCT) {
            return true;
        }
        if (prev != null && prev.end() == t.start() && prev.isWordLike()) {
            String w = prev.text();
            char last = w.charAt(w.length() - 1);
            if ((last == 's' || last == 'S') && next.isWordLike() && next.start() > t.end()) {
                return false;
            }
        }
        return prev != null && prev.end() == t.start();
    }

    private static final class Builder {
        final int index;
        final int depth;
        final int parent;
        final int openToken;
        final int start;
        final int contentStart;
        int closeToken = -1;
        int end;
        int contentEnd;
        boolean continuesNext;

        Builder(int index, int depth, int parent, int openToken, int start, int contentStart) {
            this.index = index;
            this.depth = depth;
            this.parent = parent;
            this.openToken = openToken;
            this.start = start;
            this.contentStart = contentStart;
            this.end = contentStart;
            this.contentEnd = contentStart;
        }

        void close(int tokenIndex, Token mark) {
            closeToken = tokenIndex;
            contentEnd = mark.start();
            end = mark.end();
        }
    }
}
