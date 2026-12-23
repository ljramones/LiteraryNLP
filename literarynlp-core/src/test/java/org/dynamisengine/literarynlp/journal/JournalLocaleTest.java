package org.dynamisengine.literarynlp.journal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * F2 (LIT-002A): a store's file names and the library's messages do not depend on the default locale. In
 * the handoff, generation directories were named with the locale's digits ({@code g۰۰۰۰۰۱} under Persian), so
 * a store created in one locale could not be opened in another, and enum names were lower-cased with the
 * Turkish dotless i.
 */
class JournalLocaleTest {
    @TempDir
    Path tmp;

    static List<String> probe(String language, String country, String mode, Path dir) throws Exception {
        String cp = System.getProperty("surefire.test.class.path", System.getProperty("java.class.path"));
        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        Process p = new ProcessBuilder(java, "-Duser.language=" + language, "-Duser.country=" + country,
                "-Dfile.encoding=UTF-8", "-cp", cp, LocaleProbe.class.getName(), mode, dir.toString())
                .redirectErrorStream(true).start();
        String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertTrue(p.waitFor(120, TimeUnit.SECONDS));
        assertEquals(0, p.exitValue(), out);
        return out.lines().toList();
    }

    @Test
    void aStoreCreatedUnderNativeDigitLocalesOpensEverywhereWithTheSameFiles() throws Exception {
        List<String> expected = null;
        for (String[] create : new String[][] {{"fa", "IR"}, {"bn", "BD"}, {"en", "US"}}) {
            Path dir = tmp.resolve("store-" + create[0]);
            List<String> made = probe(create[0], create[1], "create", dir);
            assertTrue(made.getFirst().matches("files \\[[ -~]*]"), "ASCII file names: " + made.getFirst());
            for (String[] read : new String[][] {{"en", "US"}, {"tr", "TR"}, {"fa", "IR"}}) {
                assertEquals(made, probe(read[0], read[1], "read", dir), create[0] + " store read under " + read[0]);
            }
            if (expected == null) {
                expected = made;
            }
            assertEquals(expected, made, "identical files and texts whatever the locale");
        }
    }

    @Test
    void messagesUseLocaleIndependentCase() throws Exception {
        Path dir = tmp.resolve("s");
        List<String> tr = probe("tr", "TR", "create", dir);
        assertEquals("reason th:x is not a unit", tr.getLast());
    }
}
