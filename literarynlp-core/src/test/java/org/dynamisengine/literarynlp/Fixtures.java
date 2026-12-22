package org.dynamisengine.literarynlp;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.Map;
import org.dynamisengine.literarynlp.editorial.Setting;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.source.Book;
import org.dynamisengine.literarynlp.source.BookJson;

/** Access to the frozen qualification fixtures. Only the dev story's labels are used by unit tests. */
public final class Fixtures {
    private Fixtures() {
    }

    /** The fixtures directory. */
    public static Path root() {
        String p = System.getProperty("literarynlp.fixtures");
        return p != null ? Path.of(p) : Path.of("..", "fixtures");
    }

    /** The dev story. */
    public static Book devBook() {
        try {
            return BookJson.read(root().resolve("dev/lantern-ferry.book.json"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The dev story's setting. */
    public static Setting devSetting() {
        try {
            return Setting.read(root().resolve("dev/lantern-ferry.setting.json"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The dev story's labels. */
    public static Map<String, Object> devLabels() {
        return json("dev/lantern-ferry.labels.json");
    }

    /** A fixture JSON object. */
    public static Map<String, Object> json(String relative) {
        try {
            return Json.parseObject(BookJson.readStrictUtf8(root().resolve(relative)));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
