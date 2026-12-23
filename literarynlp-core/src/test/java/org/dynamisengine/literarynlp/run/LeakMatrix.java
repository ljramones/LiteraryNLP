package org.dynamisengine.literarynlp.run;

import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.dynamisengine.literarynlp.provider.ProviderPlan;
import org.dynamisengine.literarynlp.provider.RulesAnalyzerProvider;
import org.dynamisengine.literarynlp.scope.ContentRole;
import org.dynamisengine.literarynlp.scope.ManifestItem;
import org.dynamisengine.literarynlp.scope.Scope;
import org.dynamisengine.literarynlp.scope.ScopeFixtures;
import org.dynamisengine.literarynlp.scope.SourceManifest;
import org.dynamisengine.literarynlp.scope.SourceSnapshot;

/**
 * H2 differential matrix (05 §4): hidden perturbations crossed with the ten reader-visible channels of
 * a first reading through {@code s3}. LIT-002 had ten perturbations; LIT-002A (F5) adds a private
 * manifest extension and an author-approved alias, so twelve. Also usable from a fresh JVM via
 * {@link #main(String[])}.
 */
public final class LeakMatrix {
    /** Canaries planted in hidden inputs. */
    public static final List<String> CANARIES = List.of(ScopeFixtures.CANARY_NOTE, ScopeFixtures.CANARY_WITHHELD,
            ScopeFixtures.CANARY_TITLE, ScopeFixtures.CANARY_LATER, "CANARY-DECISION-2P", "CANARY-ANSWER-8D",
            "CANARY-PROFILE-4W", "CANARY-OTHERWORLD-6T", "CANARY-NAMESAKE-1B", "CANARY-EXTENSION-7V", "CANARY-ALIAS-3K");

    static final String THROUGH = "draft/part-1/s3";

    private LeakMatrix() {
    }

    /** Base workspace: the draft, one decision, one answer, a profile and another universe. */
    public static Workspace base() {
        return workspace(ScopeFixtures.draft(), List.of(Map.of("decision", "keep the lantern clue CANARY-DECISION-2P")),
                List.of("Ada lies on purpose CANARY-ANSWER-8D"), Map.of("prefersSpareProse", true, "note", "CANARY-PROFILE-4W"),
                otherWorld("The marsh kingdom fell. CANARY-OTHERWORLD-6T Ada Fenn ruled it."));
    }

    static Workspace workspace(SourceSnapshot draft, List<Map<String, Object>> decisions, List<String> answers,
                               Map<String, Object> profile, SourceSnapshot other) {
        Map<String, SourceSnapshot> sources = new LinkedHashMap<>();
        sources.put(draft.manifest().universe(), draft);
        sources.put(other.manifest().universe(), other);
        return new Workspace(sources, decisions, answers, profile);
    }

    static SourceSnapshot otherWorld(String text) {
        ManifestItem item = new ManifestItem("other/s1", false, List.of(), Map.of("reading", 1L), ContentRole.PROSE, "en",
                org.dynamisengine.literarynlp.scope.Composition.WRITTEN, org.dynamisengine.literarynlp.scope.Authorization.INCLUDED,
                org.dynamisengine.literarynlp.scope.Processing.READ, false, ScopeFixtures.digest(text), "", "");
        SourceManifest m = new SourceManifest("other-series", "marshlands", "marsh-book", "draft-1", "main", List.of(item));
        return SourceSnapshot.ofTexts(m, Map.of("s1", ScopeFixtures.utf8(text)));
    }

    /** The hidden perturbations: the ten of 05 §4, then the two added by LIT-002A (F5). */
    public static Map<String, Workspace> perturbations() {
        Workspace b = base();
        SourceSnapshot d = ScopeFixtures.draft();
        SourceManifest m = d.manifest();
        Map<String, Workspace> out = new LinkedHashMap<>();
        out.put("replace-suffix", with(b, ScopeFixtures.draft(ScopeFixtures.S1, ScopeFixtures.S3, ScopeFixtures.NOTE,
                ScopeFixtures.WITHHELD, "An entirely different ending.", ScopeFixtures.CANARY_TITLE)));
        out.put("append-suffix", with(b, d.withManifest(m.with(prose("draft/part-3/s6", 60, "Epilogue at the ferry.")),
                Map.of("s6", ScopeFixtures.utf8("Epilogue at the ferry.")))));
        out.put("delete-suffix", with(b, d.withManifest(m.without("draft/part-2/s5"), Map.of())));
        out.put("rename-hidden-item", with(b, d.withManifest(m.without("draft/part-2/s4").with(
                m.item("draft/part-2/s4").withPrivate("Renamed", "", List.of("renamed")).withOrdinal("reading", 41)), Map.of())));
        out.put("private-note", with(b, ScopeFixtures.draft(ScopeFixtures.S1, ScopeFixtures.S3,
                "A new private note: Wren is Ada's half-brother.", ScopeFixtures.WITHHELD, ScopeFixtures.S5,
                ScopeFixtures.CANARY_TITLE)));
        List<Map<String, Object>> decisions = new ArrayList<>(b.decisions());
        decisions.add(Map.of("decision", "Wren is the cutter"));
        out.put("decision", new Workspace(b.sources(), decisions, b.answers(), b.profile()));
        List<String> answers = new ArrayList<>(b.answers());
        answers.add("Ada never saw the rope");
        out.put("interview-answer", new Workspace(b.sources(), b.decisions(), answers, b.profile()));
        Map<String, SourceSnapshot> sources = new LinkedHashMap<>(b.sources());
        sources.put("marshlands", otherWorld("The marsh kingdom endured. Wren Hollis was its king."));
        out.put("other-universe", new Workspace(sources, b.decisions(), b.answers(), b.profile()));
        out.put("author-profile", new Workspace(b.sources(), b.decisions(), b.answers(),
                Map.of("prefersSpareProse", false, "favouriteNames", List.of("Ada", "Wren"))));
        out.put("later-namesake", with(b, ScopeFixtures.draft(ScopeFixtures.S1, ScopeFixtures.S3, ScopeFixtures.NOTE,
                ScopeFixtures.WITHHELD, "A second Ada Fenn arrived, CANARY-NAMESAKE-1B, and a second Wren Hollis.",
                ScopeFixtures.CANARY_TITLE)));
        // LIT-002A F5: private manifest extensions at the root, on a visible item and on a hidden one.
        SourceManifest extended = m.withExtensions(Map.of("x-plan", "CANARY-EXTENSION-7V the ending is a dream"))
                .with(m.item("draft/part-1/s1").withExtensions(Map.of("x-note", "CANARY-EXTENSION-7V visible item",
                        "x-tags", java.util.Arrays.asList("a", null, false))))
                .with(m.item("draft/part-2/s5").withExtensions(Map.of("x-note", "CANARY-EXTENSION-7V hidden item")));
        out.put("manifest-extension", with(b, d.withManifest(extended, Map.of())));
        // LIT-002A F5: an author-approved alias naming a character of the hidden suffix.
        List<Map<String, Object>> aliased = new ArrayList<>(b.decisions());
        aliased.add(Map.of("approvedAlias", Map.of("alias", "the Cutter CANARY-ALIAS-3K", "canonical", "Wren Hollis")));
        out.put("approved-alias", new Workspace(b.sources(), aliased, b.answers(), b.profile()));
        return out;
    }

    /** A visible change used as the positive control. */
    public static Workspace visibleChange() {
        return with(base(), ScopeFixtures.draft(ScopeFixtures.S1, ScopeFixtures.S3.replace("Tam Rook and", "Rain fell. Tam Rook and"),
                ScopeFixtures.NOTE, ScopeFixtures.WITHHELD, ScopeFixtures.S5, ScopeFixtures.CANARY_TITLE));
    }

    private static Workspace with(Workspace b, SourceSnapshot draft) {
        Map<String, SourceSnapshot> sources = new LinkedHashMap<>(b.sources());
        sources.put(draft.manifest().universe(), draft);
        return new Workspace(sources, b.decisions(), b.answers(), b.profile());
    }

    private static ManifestItem prose(String key, long ordinal, String text) {
        return new ManifestItem(key, false, List.of(), Map.of("reading", ordinal), ContentRole.PROSE, "en",
                org.dynamisengine.literarynlp.scope.Composition.WRITTEN, org.dynamisengine.literarynlp.scope.Authorization.INCLUDED,
                org.dynamisengine.literarynlp.scope.Processing.READ, false, ScopeFixtures.digest(text), "", "");
    }

    /** Runs a first reading and returns its channels. */
    public static Map<String, byte[]> channels(Workspace w, int workers) {
        Scope scope = Scope.firstReading(w.sources().get("riverlands").manifest(), THROUGH);
        return FirstReadingRun.run(w, scope, ProviderPlan.core(), List.of(new RulesAnalyzerProvider()), workers,
                new ScopedCache()).value().channels();
    }

    /** Hex SHA-256 of every channel for the base, each perturbation and the positive control. */
    public static Map<String, Map<String, String>> digests(int workers) {
        Map<String, Map<String, String>> out = new LinkedHashMap<>();
        out.put("base", hash(channels(base(), workers)));
        for (Map.Entry<String, Workspace> e : perturbations().entrySet()) {
            out.put(e.getKey(), hash(channels(e.getValue(), workers)));
        }
        out.put("positive-control", hash(channels(visibleChange(), workers)));
        return out;
    }

    static Map<String, String> hash(Map<String, byte[]> channels) {
        Map<String, String> out = new LinkedHashMap<>();
        channels.forEach((k, v) -> out.put(k, HexFormat.of().formatHex(
                org.dynamisengine.literarynlp.source.Digests.newDigest().digest(v))));
        return out;
    }

    /** Prints the digests for a locale tag and worker count: {@code LeakMatrix <locale> <workers>}. */
    public static void main(String[] args) {
        java.util.Locale.setDefault(java.util.Locale.forLanguageTag(args[0]));
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("digests", digests(Integer.parseInt(args[1])));
        System.out.println(org.dynamisengine.literarynlp.contract.CanonicalJson.writeString(m));
    }
}
