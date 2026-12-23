package org.dynamisengine.literarynlp.journal;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;
import org.dynamisengine.literarynlp.contract.Outcome;
import org.dynamisengine.literarynlp.contract.Status;

/** Test helpers. */
final class J {
    private J() {
    }

    static JournalStore open(Path dir) throws IOException {
        return ((Outcome.Complete<JournalStore>) JournalStore.open(dir)).result();
    }

    static JournalStore open(Path dir, Faults faults) throws IOException {
        return ((Outcome.Complete<JournalStore>) JournalStore.open(dir, JournalStore.Limits.DEFAULT, faults, true)).result();
    }

    static AppendRequest req(JournalStore s, String key, String text) {
        return new AppendRequest(key, s.head(), "decision", Map.of("text", text));
    }

    static Outcome<Commit> append(JournalStore s, String key, String text) throws IOException {
        return s.append(req(s, key, text), Cancellation.NONE);
    }

    static Commit ok(Outcome<Commit> o) {
        if (o instanceof Outcome.Complete<Commit> c) {
            return c.result();
        }
        throw new AssertionError("expected a commit, got " + o);
    }

    static Status refused(Outcome<?> o) {
        if (o instanceof Outcome.Refused<?> r) {
            return r.status();
        }
        throw new AssertionError("expected a refusal, got " + o);
    }

    static Path journal(Path dir, long generation) {
        return dir.resolve(String.format("g%06d", generation)).resolve("journal.lnj");
    }
}
