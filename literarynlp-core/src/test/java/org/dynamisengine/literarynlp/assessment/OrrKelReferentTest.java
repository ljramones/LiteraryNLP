package org.dynamisengine.literarynlp.assessment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.UnaryOperator;
import org.dynamisengine.literarynlp.journal.Entry;
import org.dynamisengine.literarynlp.journal.JournalStore;
import org.dynamisengine.literarynlp.revision.Ledger;
import org.dynamisengine.literarynlp.revision.Topic;
import org.dynamisengine.literarynlp.scope.Projection;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * F4 (LIT-002A): the Orr/Kel prompt asks which event Kel's "it" names. Choosing "the cutting of the rope"
 * answers that question only. It does not make Kel a second witness, and the author's unclassified reply is
 * kept as words, never split into approved facts. The handoff offered "Yes: the cutting of the rope (Kel
 * becomes a second witness)".
 */
class OrrKelReferentTest {
    static final UnaryOperator<String> ALIAS = AuthorInterviewTest.ALIAS;
    static final Topic SAW_IT = AuthorInterviewTest.SAW_IT;
    static final String REPLY = "Kel saw the severed rope later. I want the first reading to suggest a lie.";

    @TempDir
    Path tmp;

    Path dir;
    Projection projection;

    @BeforeEach
    void present() throws IOException {
        dir = tmp.resolve("store");
        projection = OrrKel.retrospective(OrrKel.snapshot());
        JournalStore store = JournalStore.open(dir).value();
        SealedAssessment a = OrrKel.sealed();
        Assessments.store(store, a);
        Assessments.present(store, a, "test-consumer");
    }

    private AuthorInterview session() throws IOException {
        return AuthorInterview.open(JournalStore.open(dir).value(), projection, ALIAS).value();
    }

    private List<Entry> entries() throws IOException {
        return JournalStore.open(dir).value().entries();
    }

    @Test
    void theOptionsAnswerOnlyWhichEventKelMeans() throws IOException {
        AuthorInterview.Asked q = session().current().orElseThrow();
        assertEquals("q1", q.questionId());
        AuthorInterview.Alternative first = q.alternatives().getFirst();
        assertEquals("cutting", first.id());
        assertEquals("Yes, Kel means the cutting of the rope", first.label());
        for (AuthorInterview.Alternative a : q.alternatives()) {
            String words = (a.label() + " " + a.consequence()).toLowerCase(Locale.ROOT);
            assertFalse(words.contains("witness"), "an answer about reference claims no witness: " + a);
            assertFalse(words.contains("lie") || words.contains("lying"), "nor a lie: " + a);
        }
        assertTrue(first.consequence().contains("Kel\u2019s own claim"), first.consequence());
    }

    @Test
    void choosingTheCuttingRecordsTheReferentAndNothingAboutWhatKelSaw() throws IOException {
        int before = entries().size();
        session().respond("q1", AuthorInterview.Action.CONFIRM, "Yes, Kel means the cutting.", null,
                AuthorInterview.Concerns.UNCLASSIFIED, null).value();
        List<Entry> after = entries();
        assertEquals(before + 1, after.size(), "one answer, and no derived records");
        Map<String, Object> body = after.getLast().body();
        assertEquals("cutting", body.get("alternative"));
        assertEquals("Yes, Kel means the cutting.", body.get("answer"));
        AuthorInterview.Answer kept = session().recall(SAW_IT).answers().getFirst();
        assertEquals("cutting", kept.adopted().id());
        assertEquals(AuthorInterview.Concerns.UNCLASSIFIED, kept.concerns(),
                "adopting the referent is not a statement about world truth or what Kel perceived");
        assertEquals(OrrKel.sealed().entries(), AuthorInterview.open(JournalStore.open(dir).value(), projection, ALIAS)
                .value().assessment().entries(), "the sealed reading is unchanged by the answer");
    }

    @Test
    void theUnclassifiedReplyIsKeptWordForWordAndItsClausesAreNotPromoted() throws IOException {
        int before = entries().size();
        session().answer("q1", REPLY, null, "open").value();
        List<Entry> after = entries();
        assertEquals(before + 1, after.size(), "no fact, decision or classification is derived from the reply");
        assertEquals(REPLY, after.getLast().body().get("answer"));
        assertFalse(after.getLast().body().containsKey("alternative"));
        AuthorInterview.Answer kept = session().recall(SAW_IT).answers().getFirst();
        assertNull(kept.adopted(), "the echo 'open' is not adopted");
        assertEquals(AuthorInterview.Concerns.UNCLASSIFIED, kept.concerns());
        assertEquals(Ledger.Authority.ACTIVE, kept.authority());
        for (Entry e : after) {
            String text = String.valueOf(e.body());
            assertFalse(!e.equals(after.getLast()) && text.contains("severed"), "no other record mentions the reply");
        }
    }
}
