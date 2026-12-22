package org.dynamisengine.literarynlp.source;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.json.JsonWritable;

/**
 * Exports a book as one plain-text file for external tools such as Python BookNLP, with a manifest
 * that maps every paragraph back to its exact place in the file.
 *
 * <p>Convention {@code literarynlp.plaintext.v1}: the texts of the non-empty paragraphs, in reading
 * order, joined by {@code "\n\n"}, followed by one {@code "\n"}. Chapter titles are not exported.
 * Paragraph text is written byte for byte, so a CRLF inside a paragraph stays a CRLF. Empty
 * paragraphs are omitted from the file but listed in the manifest with zero length.
 */
public final class PlainTextExport {
    /** Convention name recorded in manifests. */
    public static final String CONVENTION = "literarynlp.plaintext.v1";

    private PlainTextExport() {
    }

    /**
     * The exported text and its manifest.
     *
     * @param text     the file content
     * @param manifest where each paragraph lies in it
     */
    public record Export(String text, Manifest manifest) {
        /** The file content as UTF-8 bytes. */
        public byte[] bytes() {
            return text.getBytes(StandardCharsets.UTF_8);
        }
    }

    /**
     * Placement of every paragraph in an exported file.
     *
     * @param convention   export convention
     * @param documentId   document identifier
     * @param bookRevision revision of the exported book
     * @param fileSha256   digest of the exported bytes
     * @param entries      one entry per paragraph, empty ones included
     */
    public record Manifest(String convention, String documentId, String bookRevision, String fileSha256,
                           List<Entry> entries) implements JsonWritable {
        /** Defensive copy. */
        public Manifest {
            entries = List.copyOf(entries);
        }

        @Override
        public Object toJson() {
            Map<String, Object> m = Json.obj();
            m.put("convention", convention);
            m.put("documentId", documentId);
            m.put("bookRevision", bookRevision);
            m.put("fileSha256", fileSha256);
            List<Object> es = new ArrayList<>();
            for (Entry e : entries) {
                es.add(e.toJson());
            }
            m.put("paragraphs", es);
            return m;
        }

        /** Reads a manifest written by {@link #toJson()}. */
        public static Manifest fromJson(Map<String, Object> m) {
            List<Entry> es = new ArrayList<>();
            for (Map<String, Object> e : Json.objects(m, "paragraphs")) {
                es.add(new Entry(Json.str(e, "paragraphId"), Json.str(e, "paragraphDigest"),
                        Json.integer(e, "utf16Start"), Json.integer(e, "codePointStart"), Json.integer(e, "utf8Start"),
                        Json.integer(e, "utf16Length")));
            }
            return new Manifest(Json.str(m, "convention"), Json.str(m, "documentId"), Json.str(m, "bookRevision"),
                    Json.str(m, "fileSha256"), es);
        }
    }

    /**
     * Where one paragraph starts in the exported file.
     *
     * @param paragraphId     paragraph identifier
     * @param paragraphDigest digest of the paragraph text
     * @param utf16Start      start in UTF-16 units of the decoded file
     * @param codePointStart  start in code points of the decoded file
     * @param utf8Start       start in bytes of the file
     * @param utf16Length     paragraph length in UTF-16 units (0 for omitted empty paragraphs)
     */
    public record Entry(String paragraphId, String paragraphDigest, int utf16Start, int codePointStart, int utf8Start,
                        int utf16Length) implements JsonWritable {
        @Override
        public Object toJson() {
            Map<String, Object> m = Json.obj();
            m.put("paragraphId", paragraphId);
            m.put("paragraphDigest", paragraphDigest);
            m.put("utf16Start", utf16Start);
            m.put("codePointStart", codePointStart);
            m.put("utf8Start", utf8Start);
            m.put("utf16Length", utf16Length);
            return m;
        }
    }

    /** Exports a book. */
    public static Export export(Book book) {
        StringBuilder out = new StringBuilder();
        List<Entry> entries = new ArrayList<>();
        int codePoints = 0;
        int bytes = 0;
        boolean first = true;
        for (Paragraph p : book.paragraphs()) {
            if (p.isEmpty()) {
                entries.add(new Entry(p.id(), p.digest(), out.length(), codePoints, bytes, 0));
                continue;
            }
            if (!first) {
                out.append("\n\n");
                codePoints += 2;
                bytes += 2;
            }
            first = false;
            entries.add(new Entry(p.id(), p.digest(), out.length(), codePoints, bytes, p.text().length()));
            out.append(p.text());
            codePoints += p.text().codePointCount(0, p.text().length());
            bytes += TextUnits.utf8Length(p.text());
        }
        out.append('\n');
        String text = out.toString();
        Manifest manifest = new Manifest(CONVENTION, book.documentId(), book.revision(),
                Digests.sha256(text.getBytes(StandardCharsets.UTF_8)), entries);
        return new Export(text, manifest);
    }
}
