package org.dynamisengine.literarynlp.source;

import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * An immutable, ordered book: chapters of paragraphs with stable identifiers.
 *
 * <p>The book never alters text. Identifiers must be unique across chapters and paragraphs. The
 * {@linkplain #revision() revision digest} covers the document id, every chapter id and title, and
 * every paragraph id and text in order, so any edit, insertion, deletion or reordering changes it.
 */
public final class Book {
    /** Schema name of the JSON book format read by {@code BookJson}. */
    public static final String SCHEMA = "literarynlp.book.v1";

    private final String documentId;
    private final String title;
    private final List<Chapter> chapters;
    private final List<Paragraph> paragraphs;
    private final Map<String, ParagraphLocation> locations;
    private final String revision;

    /**
     * Creates a book.
     *
     * @param documentId stable document identifier
     * @param title      title as written
     * @param chapters   chapters in reading order
     * @throws IllegalArgumentException on duplicate or malformed identifiers
     */
    public Book(String documentId, String title, List<Chapter> chapters) {
        Ids.requireValid(documentId, "document");
        this.documentId = documentId;
        this.title = Objects.requireNonNull(title, "title");
        this.chapters = List.copyOf(chapters);
        List<Paragraph> all = new ArrayList<>();
        Map<String, ParagraphLocation> index = new HashMap<>();
        java.util.Set<String> chapterIds = new java.util.HashSet<>();
        for (int c = 0; c < this.chapters.size(); c++) {
            Chapter chapter = this.chapters.get(c);
            if (!chapterIds.add(chapter.id())) {
                throw new IllegalArgumentException("duplicate chapter id " + chapter.id());
            }
            for (int p = 0; p < chapter.paragraphs().size(); p++) {
                Paragraph paragraph = chapter.paragraphs().get(p);
                if (index.containsKey(paragraph.id()) || chapterIds.contains(paragraph.id())) {
                    throw new IllegalArgumentException("duplicate paragraph id " + paragraph.id());
                }
                index.put(paragraph.id(), new ParagraphLocation(chapter.id(), c, p, all.size()));
                all.add(paragraph);
            }
        }
        for (String chapterId : chapterIds) {
            if (index.containsKey(chapterId)) {
                throw new IllegalArgumentException("id " + chapterId + " used for a chapter and a paragraph");
            }
        }
        this.paragraphs = Collections.unmodifiableList(all);
        this.locations = Collections.unmodifiableMap(index);
        this.revision = computeRevision();
    }

    /** Stable document identifier. */
    public String documentId() {
        return documentId;
    }

    /** Title as written. */
    public String title() {
        return title;
    }

    /** Chapters in reading order. */
    public List<Chapter> chapters() {
        return chapters;
    }

    /** Every paragraph in reading order, empty paragraphs included. */
    public List<Paragraph> paragraphs() {
        return paragraphs;
    }

    /** Looks up a paragraph by identifier. */
    public Optional<Paragraph> paragraph(String paragraphId) {
        ParagraphLocation location = locations.get(paragraphId);
        return location == null ? Optional.empty() : Optional.of(paragraphs.get(location.globalIndex()));
    }

    /** Where a paragraph sits in the book. */
    public Optional<ParagraphLocation> location(String paragraphId) {
        return Optional.ofNullable(locations.get(paragraphId));
    }

    /** Looks up a chapter by identifier. */
    public Optional<Chapter> chapter(String chapterId) {
        for (Chapter chapter : chapters) {
            if (chapter.id().equals(chapterId)) {
                return Optional.of(chapter);
            }
        }
        return Optional.empty();
    }

    /** Digest of the whole ordered book, as {@code sha256:<hex>}. */
    public String revision() {
        return revision;
    }

    /**
     * A new book holding only the first {@code chapterCount} chapters. The prefix shares no mutable
     * state with this book; its revision depends only on the retained chapters.
     */
    public Book prefix(int chapterCount) {
        if (chapterCount < 0 || chapterCount > chapters.size()) {
            throw new IndexOutOfBoundsException("chapter count " + chapterCount + " outside [0, " + chapters.size() + "]");
        }
        return new Book(documentId, title, chapters.subList(0, chapterCount));
    }

    /** A new book with one paragraph's text replaced; every identifier is kept. */
    public Book withParagraphText(String paragraphId, String newText) {
        ParagraphLocation location = locations.get(paragraphId);
        if (location == null) {
            throw new IllegalArgumentException("unknown paragraph " + paragraphId);
        }
        List<Chapter> copy = new ArrayList<>(chapters);
        Chapter chapter = copy.get(location.chapterIndex());
        List<Paragraph> ps = new ArrayList<>(chapter.paragraphs());
        ps.set(location.indexInChapter(), new Paragraph(paragraphId, newText));
        copy.set(location.chapterIndex(), new Chapter(chapter.id(), chapter.title(), ps));
        return new Book(documentId, title, copy);
    }

    /** A new book with a chapter appended at the end. */
    public Book withAppendedChapter(Chapter chapter) {
        List<Chapter> copy = new ArrayList<>(chapters);
        copy.add(chapter);
        return new Book(documentId, title, copy);
    }

    private String computeRevision() {
        MessageDigest digest = Digests.newDigest();
        Digests.update(digest, SCHEMA);
        Digests.update(digest, documentId);
        Digests.update(digest, title);
        for (Chapter chapter : chapters) {
            Digests.update(digest, "chapter");
            Digests.update(digest, chapter.id());
            Digests.update(digest, chapter.title());
            for (Paragraph paragraph : chapter.paragraphs()) {
                Digests.update(digest, paragraph.id());
                Digests.update(digest, paragraph.text());
            }
        }
        return Digests.finish(digest);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Book other && other.revision.equals(revision);
    }

    @Override
    public int hashCode() {
        return revision.hashCode();
    }

    @Override
    public String toString() {
        return "Book[" + documentId + ", " + chapters.size() + " chapters, " + paragraphs.size() + " paragraphs, " + revision + "]";
    }

    /**
     * Position of a paragraph.
     *
     * @param chapterId      owning chapter
     * @param chapterIndex   zero-based chapter position
     * @param indexInChapter zero-based position within the chapter
     * @param globalIndex    zero-based position in the whole book
     */
    public record ParagraphLocation(String chapterId, int chapterIndex, int indexInChapter, int globalIndex) {
    }
}
