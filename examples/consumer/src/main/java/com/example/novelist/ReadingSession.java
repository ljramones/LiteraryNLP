package com.example.novelist;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import org.dynamisengine.literarynlp.analysis.Analysis;
import org.dynamisengine.literarynlp.analysis.Analyzer;
import org.dynamisengine.literarynlp.editorial.Setting;
import org.dynamisengine.literarynlp.interview.Decision;
import org.dynamisengine.literarynlp.interview.DecisionLog;
import org.dynamisengine.literarynlp.interview.Interview;
import org.dynamisengine.literarynlp.interview.Question;
import org.dynamisengine.literarynlp.reading.FirstReading;
import org.dynamisengine.literarynlp.reading.Journal;
import org.dynamisengine.literarynlp.reading.Reinterpretation;
import org.dynamisengine.literarynlp.source.Book;
import org.dynamisengine.literarynlp.source.BookJson;
import org.dynamisengine.literarynlp.source.Evidence;

/**
 * The demo a novelist would run: read the top question, inspect both passages, correct the
 * interpretation, and see the retrospective change while the first-reading journal stays intact.
 * Uses only the library's public API.
 */
public final class ReadingSession {
    private final Book book;
    private final Analysis analysis;
    private final List<Journal> journals;
    private final Setting setting;
    private Interview.State state;

    /** Opens a story with its setting and an existing decision log. */
    public ReadingSession(Path story, Path settingFile, DecisionLog log) throws IOException {
        this.book = BookJson.read(story);
        this.setting = Setting.read(settingFile);
        this.analysis = Analyzer.analyze(book);
        this.journals = FirstReading.read(book);
        this.state = Interview.state(analysis, journals, setting, log);
    }

    /** The first-reading journals, one per chapter. */
    public List<Journal> journals() {
        return journals;
    }

    /** The current interview state. */
    public Interview.State state() {
        return state;
    }

    /** The highest-ranked open question, with the effect of each answer. */
    public Question topQuestion() {
        return Interview.questions(state, 1).getFirst();
    }

    /** Records an answer and returns the decision. */
    public Decision answer(Question q, Decision.Type type, String explanationId, String note) {
        Decision d = Interview.decide(state, q, type, explanationId, null, note);
        state = Interview.state(analysis, journals, setting, state.log().with(d));
        return d;
    }

    /** Prints a question with its passages and explanations. */
    public static String describe(Question q) {
        StringBuilder sb = new StringBuilder(q.prompt()).append('\n');
        for (Evidence e : q.evidence()) {
            sb.append("  ").append(e.citation().locator()).append(" “").append(e.citation().text()).append("”\n");
        }
        for (Question.Explanation x : q.explanations()) {
            sb.append("  [").append(x.id()).append("] ").append(x.text()).append('\n');
            if (x.effect() != null) {
                x.effect().changes().forEach(c -> sb.append("      → ").append(c).append('\n'));
            }
        }
        return sb.toString();
    }

    /** Runs the demo on a story and setting given as arguments. */
    public static void main(String[] args) throws IOException {
        ReadingSession s = new ReadingSession(Path.of(args[0]), Path.of(args[1]), DecisionLog.empty());
        String before = s.journals().get(2).digest();
        Question q = s.topQuestion();
        System.out.println(describe(q));
        Question.Explanation choice = q.explanations().get(1);
        Decision d = s.answer(q, Decision.Type.CORRECT, choice.id(), "chosen in the demo");
        System.out.println("Recorded " + d.id() + ": " + choice.text());
        for (Reinterpretation r : s.state().view().reinterpretations()) {
            if (r.cause().equals("AUTHOR")) {
                System.out.println("Retrospective: " + r.firstReading() + " ⇒ " + r.retrospective());
            }
        }
        System.out.println("Chapter 3 journal unchanged: " + before.equals(FirstReading.read(s.book).get(2).digest()));
    }
}
