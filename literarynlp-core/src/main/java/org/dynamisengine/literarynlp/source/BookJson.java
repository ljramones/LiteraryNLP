package org.dynamisengine.literarynlp.source;

import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.dynamisengine.literarynlp.json.Json;

/**
 * Reads and writes the {@code literarynlp.book.v1} JSON format.
 *
 * <pre>{@code
 * {"schema": "literarynlp.book.v1", "documentId": "...", "title": "...",
 *  "chapters": [{"id": "ch1", "title": "...", "paragraphs": [{"id": "ch1.p1", "text": "..."}]}]}
 * }</pre>
 *
 * <p>Files must be strict UTF-8; malformed bytes are rejected rather than replaced. JSON escapes
 * keep invisible distinctions explicit: a decomposed accent can be written {@code e\u0308} and a
 * Windows line break {@code \r\n}.
 */
public final class BookJson {
    private BookJson() {
    }

    /** Reads a book file. */
    public static Book read(Path path) throws IOException {
        return parse(readStrictUtf8(path));
    }

    /** Parses book JSON text. */
    public static Book parse(String json) {
        Map<String, Object> root = Json.parseObject(json);
        String schema = Json.str(root, "schema");
        if (!Book.SCHEMA.equals(schema)) {
            throw new Json.JsonException("unsupported book schema " + schema + "; expected " + Book.SCHEMA);
        }
        List<Chapter> chapters = new ArrayList<>();
        for (Map<String, Object> ch : Json.objects(root, "chapters")) {
            List<Paragraph> paragraphs = new ArrayList<>();
            for (Map<String, Object> p : Json.objects(ch, "paragraphs")) {
                paragraphs.add(new Paragraph(Json.str(p, "id"), Json.str(p, "text")));
            }
            chapters.add(new Chapter(Json.str(ch, "id"), Json.str(ch, "title", ""), paragraphs));
        }
        return new Book(Json.str(root, "documentId"), Json.str(root, "title", ""), chapters);
    }

    /** Writes a book in the same format. */
    public static String write(Book book) {
        Map<String, Object> root = Json.obj();
        root.put("schema", Book.SCHEMA);
        root.put("documentId", book.documentId());
        root.put("title", book.title());
        List<Object> chapters = new ArrayList<>();
        for (Chapter c : book.chapters()) {
            Map<String, Object> ch = Json.obj();
            ch.put("id", c.id());
            ch.put("title", c.title());
            List<Object> ps = new ArrayList<>();
            for (Paragraph p : c.paragraphs()) {
                Map<String, Object> pm = Json.obj();
                pm.put("id", p.id());
                pm.put("text", p.text());
                ps.add(pm);
            }
            ch.put("paragraphs", ps);
            chapters.add(ch);
        }
        root.put("chapters", chapters);
        return Json.writePretty(root);
    }

    /** Reads a file as strict UTF-8, refusing malformed input. */
    public static String readStrictUtf8(Path path) throws IOException {
        byte[] bytes = Files.readAllBytes(path);
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(java.nio.ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException e) {
            throw new IOException(path.getFileName() + " is not valid UTF-8", e);
        }
    }
}
