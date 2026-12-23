package org.dynamisengine.literarynlp.journal;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;
import org.dynamisengine.literarynlp.contract.Outcome;
import org.dynamisengine.literarynlp.contract.Status;

/**
 * Subprocess writer for real-termination and multi-process tests:
 * {@code JournalWriterMain <dir> <keyPrefix> <count> <haltPoint|none|torn> <haltSequence> <tornBytes>}.
 * Prints {@code ack <key>} after each acknowledged commit. At the named boundary the process halts
 * immediately (no shutdown hooks, no finally blocks), which is a real abrupt termination.
 */
public final class JournalWriterMain {
    private JournalWriterMain() {
    }

    public static void main(String[] args) throws IOException {
        Path dir = Path.of(args[0]);
        String prefix = args[1];
        int count = Integer.parseInt(args[2]);
        String halt = args[3];
        long haltSeq = Long.parseLong(args[4]);
        int torn = Integer.parseInt(args[5]);
        Faults faults = new Faults() {
            @Override
            public int tornWriteAfter(long sequence, int frameLength) {
                return "torn".equals(halt) && sequence == haltSeq ? Math.min(torn, frameLength - 1) : -1;
            }

            @Override
            public void at(Point p, long sequence) {
                if (p.name().equals(halt) && sequence == haltSeq) {
                    Runtime.getRuntime().halt(86);
                }
            }
        };
        JournalStore s = ((Outcome.Complete<JournalStore>) JournalStore.open(dir, JournalStore.Limits.DEFAULT, faults, true))
                .result();
        for (int i = 0; i < count; i++) {
            String key = prefix + "-" + i;
            while (true) {
                Outcome<Commit> r = s.append(new AppendRequest(key, s.head(), "decision",
                        Map.of("text", "entry " + key + " Ren\u00e9e \uD842\uDFB7")), Cancellation.NONE);
                if (r instanceof Outcome.Complete<Commit>) {
                    System.out.println("ack " + key);
                    System.out.flush();
                    break;
                }
                Outcome.Refused<Commit> refused = (Outcome.Refused<Commit>) r;
                if ("torn".equals(halt) && refused.status().equals(Status.UNKNOWN)) {
                    Runtime.getRuntime().halt(87);
                }
                if (!refused.status().equals(Status.CONFLICT) && !refused.status().equals(Status.UNKNOWN)) {
                    System.out.println("refused " + refused.status().wire() + " " + refused.reason());
                    System.exit(3);
                }
                s.refresh();
                if (s.lookup(key).isPresent()) {
                    System.out.println("ack " + key);
                    System.out.flush();
                    break;
                }
            }
        }
        System.out.println("done");
    }
}
