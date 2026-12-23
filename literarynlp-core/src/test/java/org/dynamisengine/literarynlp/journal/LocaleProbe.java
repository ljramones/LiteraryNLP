package org.dynamisengine.literarynlp.journal;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.dynamisengine.literarynlp.contract.Outcome;
import org.dynamisengine.literarynlp.ontology.Meta;
import org.dynamisengine.literarynlp.ontology.OntRecord;
import org.dynamisengine.literarynlp.ontology.OntologyStore;
import org.dynamisengine.literarynlp.ontology.Rid;

/**
 * Run in a fresh JVM under a given default locale (F2): {@code create <dir>} opens a new store and appends one
 * entry, {@code read <dir>} reopens it. Prints the managed file names, the entry texts, and an ontology
 * refusal reason whose wording contains an enum name.
 */
public final class LocaleProbe {
    private LocaleProbe() {
    }

    public static void main(String[] a) throws Exception {
        Outcome<JournalStore> o = JournalStore.open(Path.of(a[1]));
        if (!(o instanceof Outcome.Complete<JournalStore> c)) {
            System.out.println("refused: " + o);
            System.exit(3);
            return;
        }
        JournalStore s = c.result();
        if (a[0].equals("create")) {
            J.ok(s.append(new AppendRequest("locale-probe-0001", s.head(), "decision", Map.of("text", "Ilse keeps the ledger")),
                    Cancellation.NONE));
        }
        System.out.println("files " + s.managedFiles().stream().map(Path::toString).sorted().toList());
        System.out.println("texts " + s.entries().stream().map(e -> e.body().get("text")).toList());
        Outcome<OntologyStore> bad = OntologyStore.of(List.of(new OntRecord.Unit(Rid.of(Rid.Kind.THING, "x"),
                Meta.scripted("w", "main", 0), null, List.of(), null)));
        System.out.println("reason " + ((Outcome.Refused<?>) bad).reason());
    }
}
