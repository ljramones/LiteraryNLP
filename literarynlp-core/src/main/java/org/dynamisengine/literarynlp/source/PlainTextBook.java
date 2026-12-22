package org.dynamisengine.literarynlp.source;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Reads a plain-text story. Paragraphs are separated by blank lines. A paragraph that is a single
 * line beginning with {@code #} or with {@code Chapter} or {@code CHAPTER} starts a new chapter and
 * becomes its title. Paragraph text is kept exactly, apart from the separating blank lines; line
 * breaks inside a paragraph are kept as written.
 */
public final class PlainTextBook {
    private static final Pattern HEADING = Pattern.compile("^(#+\\s*.+|(?:Chapter|CHAPTER)\\b.*)$");
    private static final Pattern BLANK = Pattern.compile("(?:\\r?\\n)[ \\t]*(?:\\r?\\n)+");

    private PlainTextBook() {
    }

    /** Reads a strict UTF-8 file. */
    public static Book read(Path path, String documentId) throws IOException {
        return parse(BookJson.readStrictUtf8(path), documentId, path.getFileName().toString());
    }

    /** Parses text. */
    public static Book parse(String text, String documentId, String title) {
        String body = text.startsWith("\uFEFF") ? text.substring(1) : text;
        List<Chapter> chapters = new ArrayList<>();
        List<Paragraph> paragraphs = new ArrayList<>();
        String chapterTitle = "";
        for (String block : BLANK.split(body.strip())) {
            if (block.isBlank()) {
                continue;
            }
            String b = block.strip();
            if (!b.contains("\n") && HEADING.matcher(b).matches()) {
                if (!paragraphs.isEmpty()) {
                    chapters.add(chapter(chapters.size() + 1, chapterTitle, paragraphs));
                    paragraphs = new ArrayList<>();
                }
                chapterTitle = b.replaceFirst("^#+\\s*", "");
                continue;
            }
            paragraphs.add(new Paragraph("ch" + (chapters.size() + 1) + ".p" + (paragraphs.size() + 1), b));
        }
        if (!paragraphs.isEmpty() || chapters.isEmpty()) {
            chapters.add(chapter(chapters.size() + 1, chapterTitle, paragraphs));
        }
        return new Book(documentId, title, chapters);
    }

    private static Chapter chapter(int n, String title, List<Paragraph> paragraphs) {
        return new Chapter("ch" + n, title, List.copyOf(paragraphs));
    }
}
