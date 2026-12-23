package org.dynamisengine.literarynlp.interview;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.dynamisengine.literarynlp.analysis.Analysis;
import org.dynamisengine.literarynlp.cast.Cast;
import org.dynamisengine.literarynlp.cast.CastEntity;
import org.dynamisengine.literarynlp.cast.IdentityView;
import org.dynamisengine.literarynlp.editorial.Setting;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.reading.AuthorKnowledge;
import org.dynamisengine.literarynlp.source.Citation;
import org.dynamisengine.literarynlp.source.CitationCheck;
import org.dynamisengine.literarynlp.source.Citations;

/**
 * The author's decisions in order. The log only grows: a correction is a new decision that
 * supersedes the old one, and a withdrawal is a {@code REVOKE} decision. Replaying the log against a
 * text yields the author knowledge for the retrospective view, and a status for every decision.
 */
public final class DecisionLog {

    /** A decision's standing after replay. */
    public enum Status {
        /** Applied. */
        ACTIVE,
        /** Applied: the question stays open, lower in the list. */
        DEFERRED,
        /** Applied: the reading stays unresolved on purpose. */
        INTENTIONAL,
        /** Withdrawn by a later REVOKE. */
        REVOKED,
        /** Replaced by a later decision on the same question. */
        SUPERSEDED,
        /** A passage it cited has changed; not applied until the author decides again. */
        STALE,
        /** A character, line or name it refers to no longer exists; not applied. */
        ORPHANED,
        /** A REVOKE record. */
        REVOCATION
    }

    /**
     * The result of replaying a log.
     *
     * @param knowledge author knowledge from the applied decisions
     * @param status    decision id to status
     * @param reasons   decision id to the reason for a non-applied status
     * @param byQuestion question id to its applied decision
     */
    public record Replay(AuthorKnowledge knowledge, Map<String, Status> status, Map<String, String> reasons,
                         Map<String, Decision> byQuestion) {
        /** Read-only copies in the original order. */
        public Replay {
            status = java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(status));
            reasons = java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(reasons));
            byQuestion = java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(byQuestion));
        }
    }

    private final List<Decision> decisions;

    private DecisionLog(List<Decision> decisions) {
        this.decisions = List.copyOf(decisions);
    }

    /** An empty log. */
    public static DecisionLog empty() {
        return new DecisionLog(List.of());
    }

    /** A log of the given decisions, which must be numbered 1, 2, 3, ... */
    public static DecisionLog of(List<Decision> decisions) {
        for (int i = 0; i < decisions.size(); i++) {
            if (decisions.get(i).seq() != i + 1) {
                throw new IllegalArgumentException("decision " + decisions.get(i).id() + " has seq "
                        + decisions.get(i).seq() + ", expected " + (i + 1));
            }
        }
        return new DecisionLog(decisions);
    }

    /** Reads a JSONL log; a missing file is an empty log. */
    public static DecisionLog read(Path path) throws IOException {
        if (!Files.exists(path)) {
            return empty();
        }
        List<Decision> out = new ArrayList<>();
        for (String line : Files.readAllLines(path, StandardCharsets.UTF_8)) {
            if (!line.isBlank()) {
                out.add(Decision.fromJson(Json.parseObject(line)));
            }
        }
        return of(out);
    }

    /** Appends one decision to a JSONL file, refusing a decision out of sequence. */
    public static void append(Path path, Decision decision) throws IOException {
        DecisionLog existing = read(path);
        if (decision.seq() != existing.size() + 1) {
            throw new IllegalStateException("log " + path.getFileName() + " has " + existing.size()
                    + " decisions; this one is numbered " + decision.seq());
        }
        Files.writeString(path, Json.write(decision.toJson()) + "\n", StandardCharsets.UTF_8, StandardOpenOption.CREATE,
                StandardOpenOption.APPEND);
    }

    /** The decisions in order. */
    public List<Decision> decisions() {
        return decisions;
    }

    /** Number of decisions. */
    public int size() {
        return decisions.size();
    }

    /** A new log with one more decision. */
    public DecisionLog with(Decision d) {
        List<Decision> all = new ArrayList<>(decisions);
        all.add(d);
        return of(all);
    }

    /** The next decision id. */
    public String nextId() {
        return "d" + (decisions.size() + 1);
    }

    /** The next sequence number. */
    public int nextSeq() {
        return decisions.size() + 1;
    }

    /** Replays the log against an analysis and setting. */
    public Replay replay(Analysis analysis, Setting setting) {
        Cast cast = analysis.cast();
        Map<String, Status> status = new LinkedHashMap<>();
        Map<String, String> reasons = new LinkedHashMap<>();
        Map<String, Decision> active = new LinkedHashMap<>();
        Map<String, Decision> byId = new LinkedHashMap<>();
        for (Decision d : decisions) {
            byId.put(d.id(), d);
            if (d.type() == Decision.Type.REVOKE) {
                status.put(d.id(), Status.REVOCATION);
                Decision target = byId.get(d.revokes());
                if (target == null) {
                    reasons.put(d.id(), "no earlier decision " + d.revokes());
                    continue;
                }
                status.put(target.id(), Status.REVOKED);
                reasons.put(target.id(), "revoked by " + d.id());
                if (active.get(target.questionId()) == target) {
                    active.remove(target.questionId());
                }
                continue;
            }
            Decision previous = active.put(d.questionId(), d);
            if (previous != null) {
                status.put(previous.id(), Status.SUPERSEDED);
                reasons.put(previous.id(), "superseded by " + d.id());
            }
            status.put(d.id(), Status.ACTIVE);
        }

        List<IdentityView.Assertion> identities = new ArrayList<>();
        Map<String, String> speakers = new LinkedHashMap<>();
        Map<String, String> mentions = new LinkedHashMap<>();
        Map<String, String> resolutions = new LinkedHashMap<>();
        Set<String> spellings = new LinkedHashSet<>();
        List<List<String>> variants = new ArrayList<>();
        Map<String, Decision> applied = new LinkedHashMap<>();
        for (Decision d : active.values()) {
            String problem = staleness(analysis, d);
            if (problem != null) {
                status.put(d.id(), Status.STALE);
                reasons.put(d.id(), problem);
                continue;
            }
            problem = orphaned(cast, d);
            if (problem != null) {
                status.put(d.id(), Status.ORPHANED);
                reasons.put(d.id(), problem);
                continue;
            }
            applied.put(d.questionId(), d);
            if (d.type() == Decision.Type.DEFER) {
                status.put(d.id(), Status.DEFERRED);
                resolutions.put(d.questionId(), "DEFERRED");
                continue;
            }
            if (d.type() == Decision.Type.DELIBERATELY_AMBIGUOUS) {
                status.put(d.id(), Status.INTENTIONAL);
                resolutions.put(d.questionId(), "INTENTIONAL");
                continue;
            }
            resolutions.put(d.questionId(), "ANSWERED");
            Map<String, String> p = d.payload();
            switch (d.kind()) {
                case SPEAKER -> speakers.put(p.get("quote"), p.get("speaker"));
                case MENTION -> mentions.put(p.get("mention"), p.get("entity"));
                case IDENTITY -> identities.add(new IdentityView.Assertion(p.get("a"), p.get("b"),
                        Boolean.parseBoolean(p.get("same")), IdentityView.Source.AUTHOR, d.id()));
                case SPELLING -> {
                    String verdict = p.get("verdict");
                    boolean pair = p.containsKey("a") && p.containsKey("b");
                    switch (verdict) {
                        case "TYPO" -> {
                            resolutions.put(p.get("finding"), "ACKNOWLEDGED");
                            if (pair) {
                                identities.add(new IdentityView.Assertion(p.get("a"), p.get("b"), true,
                                        IdentityView.Source.AUTHOR, d.id()));
                            }
                        }
                        case "VARIANT" -> {
                            variants.add(List.of(p.get("suspect"), p.get("other")));
                            if (pair) {
                                identities.add(new IdentityView.Assertion(p.get("a"), p.get("b"), true,
                                        IdentityView.Source.AUTHOR, d.id()));
                            }
                        }
                        case "DISTINCT" -> {
                            spellings.add(p.get("suspect"));
                            spellings.add(p.get("other"));
                            if (pair) {
                                identities.add(new IdentityView.Assertion(p.get("a"), p.get("b"), false,
                                        IdentityView.Source.AUTHOR, d.id()));
                            }
                        }
                        default -> throw new IllegalArgumentException("unknown spelling verdict " + verdict);
                    }
                }
                case FINDING -> resolutions.put(p.get("finding"), p.get("verdict"));
                default -> throw new IllegalArgumentException("unknown kind " + d.kind());
            }
        }
        AuthorKnowledge k = new AuthorKnowledge(setting, identities, speakers, mentions, resolutions, spellings, variants);
        return new Replay(k, status, reasons, applied);
    }

    private static String staleness(Analysis analysis, Decision d) {
        for (Citation c : d.citations()) {
            CitationCheck check = Citations.verify(analysis.book(), c);
            if (check.status() != CitationCheck.Status.VALID) {
                return c.locator() + ": " + check.reason();
            }
        }
        return null;
    }

    private static String orphaned(Cast cast, Decision d) {
        for (Map.Entry<String, String> a : d.anchors().entrySet()) {
            CastEntity e = cast.entity(a.getKey()).orElse(null);
            if (e == null) {
                return "no character " + a.getKey() + " ('" + a.getValue() + "') in this revision";
            }
            if (!e.firstMention().text().equals(a.getValue())) {
                return "character " + a.getKey() + " now begins '" + e.firstMention().text() + "', not '" + a.getValue() + "'";
            }
        }
        Map<String, String> p = d.payload();
        if (p.containsKey("quote") && cast.quotes().stream().noneMatch(q -> q.id().equals(p.get("quote")))) {
            return "no quotation " + p.get("quote") + " in this revision";
        }
        if (p.containsKey("mention") && cast.mention(p.get("mention")).isEmpty()) {
            return "no mention " + p.get("mention") + " in this revision";
        }
        for (String key : List.of("speaker", "entity", "a", "b")) {
            if (p.containsKey(key) && cast.entity(p.get(key)).isEmpty()) {
                return "no character " + p.get(key) + " in this revision";
            }
        }
        return null;
    }
}
