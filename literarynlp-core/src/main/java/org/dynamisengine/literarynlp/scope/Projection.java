package org.dynamisengine.literarynlp.scope;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.dynamisengine.literarynlp.contract.DigestDomain;
import org.dynamisengine.literarynlp.contract.Outcome;
import org.dynamisengine.literarynlp.contract.Status;
import org.dynamisengine.literarynlp.contract.TypedDigest;
import org.dynamisengine.literarynlp.source.Book;
import org.dynamisengine.literarynlp.source.Chapter;
import org.dynamisengine.literarynlp.source.Citation;
import org.dynamisengine.literarynlp.source.Paragraph;
import org.dynamisengine.literarynlp.span.ByteSpan;
import org.dynamisengine.literarynlp.span.ItemSpan;
import org.dynamisengine.literarynlp.span.TextItem;

/**
 * EPI-03 / K6 physically scoped projection. The eligible subset is constructed first, from the
 * manifest and the scope, before any decoding, analysis, statistics or indexing: hidden items are
 * never decoded, counted or named. The result holds only visible items (re-keyed with projection-local
 * IDs), permitted content-free gaps, and coverage. Its digest depends on visible inputs alone, so
 * changing a withheld item, a later item, a note or another universe leaves it byte-identical.
 */
public final class Projection {

    /**
     * A visible item.
     *
     * @param id              projection-local item ID
     * @param text            exact bytes and decoded text, keyed by {@code id}
     * @param role            content role
     * @param composition     writing state ({@code PARTIAL} marks a draft in progress)
     * @param language        language hint
     * @param paragraphStarts UTF-16 start of each paragraph (line) within the item
     */
    public record Item(String id, TextItem text, String role, Composition composition, String language,
                       List<Integer> paragraphStarts) {
        /** Copies. */
        public Item {
            paragraphStarts = List.copyOf(paragraphStarts);
        }
    }

    /** What a gap marker stands for; it never carries a title or synopsis. */
    public enum GapKind {
        /** Known place with no prose. */
        UNWRITTEN,
        /** Planned material. */
        PLANNED,
        /** Material the author withholds but explicitly marks. */
        WITHHELD
    }

    /**
     * A content-free gap marker.
     *
     * @param id    positional ID ({@code gap:<after>:<n>})
     * @param kind  kind
     * @param after local ID of the preceding visible item, or {@code start}
     */
    public record Gap(String id, GapKind kind, String after) {
    }

    /** Positions (count of preceding visible items) of gaps and unavailable items, for prefixes. */
    private record Positions(List<Integer> gaps, List<Integer> unavailable) {
    }

    /**
     * Coverage of the visible boundary.
     *
     * @param complete    true only when every visible mandatory item was read
     * @param items       visible items
     * @param partial     visible items that are drafts in progress
     * @param gaps        visible gap markers
     * @param unavailable local IDs of visible mandatory items whose content failed, is missing or was not processed
     */
    public record Coverage(boolean complete, int items, int partial, int gaps, List<String> unavailable) {
        /** Copies. */
        public Coverage {
            unavailable = List.copyOf(unavailable);
        }
    }

    private final Scope scope;
    private final String workId;
    private final List<Item> items;
    private final List<Gap> gaps;
    private final Coverage coverage;
    private final String boundary;
    private final TypedDigest digest;
    private final Positions positions;

    private Projection(Scope scope, String workId, List<Item> items, List<Gap> gaps, Coverage coverage, String boundary,
                       Positions positions) {
        this.positions = positions;
        this.scope = scope;
        this.workId = workId;
        this.items = List.copyOf(items);
        this.gaps = List.copyOf(gaps);
        this.coverage = coverage;
        this.boundary = boundary;
        this.digest = TypedDigest.ofCanonical(DigestDomain.PROJECTION, canonical());
    }

    /** Projects a snapshot through a scope. */
    public static Outcome<Projection> project(SourceSnapshot snapshot, Scope scope) {
        Objects.requireNonNull(snapshot, "snapshot");
        Objects.requireNonNull(scope, "scope");
        SourceManifest m = snapshot.manifest();
        if (!m.universe().equals(scope.world()) || !m.work().equals(scope.work()) || !m.edition().equals(scope.edition())
                || !m.branch().equals(scope.branch())) {
            return refuse(scope, Status.OUT_OF_SCOPE, "the scope names another world, work, edition or branch");
        }
        if (scope.view() == Scope.View.AUTHOR && scope.audience() != Scope.Audience.AUTHOR) {
            return refuse(scope, Status.OUT_OF_SCOPE, "the author view is available to the author only");
        }
        boolean authorView = scope.view() == Scope.View.AUTHOR;
        List<ManifestItem> ordered = new ArrayList<>();
        for (ManifestItem i : m.items()) {
            if (i.ordinals().containsKey(scope.order())) {
                ordered.add(i);
            }
        }
        ordered.sort(Comparator.comparingLong(i -> i.ordinals().get(scope.order())));
        int end = ordered.size();
        if (scope.through() != null) {
            int at = -1;
            for (int k = 0; k < ordered.size(); k++) {
                if (ordered.get(k).key().equals(scope.through())) {
                    at = k;
                }
            }
            if (at < 0 || (!authorView && ordered.get(at).authorization() == Authorization.WITHHELD)) {
                return refuse(scope, Status.OUT_OF_SCOPE, "the boundary is not a visible item in this order");
            }
            end = at + 1;
        }
        List<Item> visible = new ArrayList<>();
        List<Gap> gaps = new ArrayList<>();
        List<String> unavailable = new ArrayList<>();
        List<Integer> gapAt = new ArrayList<>();
        List<Integer> unavailableAt = new ArrayList<>();
        int partial = 0;
        String after = "start";
        int run = 0;
        for (ManifestItem i : ordered.subList(0, end)) {
            boolean withheld = i.authorization() == Authorization.WITHHELD && !authorView;
            if (withheld) {
                if (i.gapVisible() && scope.policy().withheldGaps() && scope.audience() != Scope.Audience.PUBLIC) {
                    gaps.add(new Gap("gap:" + after + ":" + (++run), GapKind.WITHHELD, after));
                    gapAt.add(visible.size());
                }
                continue;
            }
            if (!scope.policy().roles().contains(i.role())) {
                continue;
            }
            if (i.composition() == Composition.UNWRITTEN || i.composition() == Composition.PLANNED) {
                if (i.gapVisible() && scope.policy().plannedGaps() && scope.audience() != Scope.Audience.PUBLIC) {
                    gaps.add(new Gap("gap:" + after + ":" + (++run),
                            i.composition() == Composition.UNWRITTEN ? GapKind.UNWRITTEN : GapKind.PLANNED, after));
                    gapAt.add(visible.size());
                }
                continue;
            }
            if (!i.composition().hasProse()) {
                continue;
            }
            String id = LocalIds.item(m.universe(), m.work(), i.key());
            byte[] bytes = snapshot.content(i.content());
            Outcome<TextItem> decoded = bytes == null ? null : TextItem.decode(id, bytes);
            if (i.processing() != Processing.READ || decoded == null || !decoded.isComplete()) {
                unavailable.add(id);
                unavailableAt.add(visible.size());
                after = id;
                run = 0;
                continue;
            }
            TextItem t = decoded.value();
            visible.add(new Item(id, t, i.role(), i.composition(), i.language(), paragraphStarts(t.text())));
            if (i.composition() == Composition.PARTIAL) {
                partial++;
            }
            after = id;
            run = 0;
        }
        String boundaryId = visible.isEmpty() ? null : visible.getLast().id();
        Coverage cov = new Coverage(unavailable.isEmpty(), visible.size(), partial, gaps.size(), unavailable);
        Projection p = new Projection(scope, LocalIds.work(m.universe(), m.work(), m.edition(), m.branch()), visible, gaps,
                cov, boundaryId, new Positions(gapAt, unavailableAt));
        if (!cov.complete()) {
            return new Outcome.Partial<>(p, Status.UNKNOWN,
                    unavailable.stream().map(u -> "item " + u + " could not be read").toList());
        }
        return Outcome.complete(p);
    }

    private static Outcome<Projection> refuse(Scope scope, Status status, String reason) {
        Outcome.Refused<Projection> r = new Outcome.Refused<>(status, reason);
        return scope.restricted() ? r.restricted() : r;
    }

    private static List<Integer> paragraphStarts(String text) {
        List<Integer> out = new ArrayList<>();
        out.add(0);
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\r') {
                if (i + 1 < text.length() && text.charAt(i + 1) == '\n') {
                    i++;
                }
                out.add(i + 1);
            } else if (c == '\n') {
                out.add(i + 1);
            }
        }
        return out;
    }

    /**
     * The projection through its {@code k}-th visible item (1-based), identical to projecting the same
     * snapshot with the boundary at that item: later items, gaps and failures are dropped, nothing is
     * computed from them. Used to run each first-reading boundary physically.
     */
    public Projection prefix(int k) {
        if (k < 1 || k > items.size()) {
            throw new IndexOutOfBoundsException("prefix " + k + " of " + items.size());
        }
        List<Gap> g = new ArrayList<>();
        List<Integer> ga = new ArrayList<>();
        for (int x = 0; x < gaps.size(); x++) {
            if (positions.gaps().get(x) < k) {
                g.add(gaps.get(x));
                ga.add(positions.gaps().get(x));
            }
        }
        List<String> u = new ArrayList<>();
        List<Integer> ua = new ArrayList<>();
        for (int x = 0; x < coverage.unavailable().size(); x++) {
            if (positions.unavailable().get(x) < k) {
                u.add(coverage.unavailable().get(x));
                ua.add(positions.unavailable().get(x));
            }
        }
        List<Item> its = items.subList(0, k);
        int partial = (int) its.stream().filter(i -> i.composition() == Composition.PARTIAL).count();
        Coverage cov = new Coverage(u.isEmpty(), its.size(), partial, g.size(), u);
        return new Projection(scope, workId, its, g, cov, its.getLast().id(), new Positions(ga, ua));
    }

    /** The scope. */
    public Scope scope() {
        return scope;
    }

    /** Projected document identifier (work-local, independent of the boundary). */
    public String workId() {
        return workId;
    }

    /** Visible items in reading order. */
    public List<Item> items() {
        return items;
    }

    /** The visible items' texts, in order, for binding. */
    public List<TextItem> texts() {
        return items.stream().map(Item::text).toList();
    }

    /** Visible gap markers. */
    public List<Gap> gaps() {
        return gaps;
    }

    /** Coverage. */
    public Coverage coverage() {
        return coverage;
    }

    /** Local ID of the last visible item, or null. */
    public String boundary() {
        return boundary;
    }

    /** K2 digest of the visible inputs. */
    public TypedDigest digest() {
        return digest;
    }

    /** Reader-visible canonical description. */
    public Map<String, Object> canonical() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("schema", "literarynlp.projection.v1");
        m.put("scope", scope.publicForm(boundary));
        m.put("work", workId);
        List<Object> list = new ArrayList<>();
        for (Item i : items) {
            Map<String, Object> im = new LinkedHashMap<>();
            im.put("id", i.id());
            im.put("revision", i.text().revision().wire());
            im.put("role", i.role());
            im.put("composition", i.composition().name());
            im.put("language", i.language());
            list.add(im);
        }
        m.put("items", list);
        List<Object> gl = new ArrayList<>();
        for (Gap g : gaps) {
            Map<String, Object> gm = new LinkedHashMap<>();
            gm.put("id", g.id());
            gm.put("kind", g.kind().name());
            gm.put("after", g.after());
            gl.add(gm);
        }
        m.put("gaps", gl);
        Map<String, Object> c = new LinkedHashMap<>();
        c.put("complete", coverage.complete());
        c.put("items", (long) coverage.items());
        c.put("partial", (long) coverage.partial());
        c.put("gaps", (long) coverage.gaps());
        c.put("unavailable", new ArrayList<Object>(coverage.unavailable()));
        m.put("coverage", c);
        return m;
    }

    /**
     * The visible items as a 0.1.0 {@link Book}: one chapter per item, one paragraph per line, the
     * work-local document ID and no title. Analysis of this book can only see visible text.
     */
    public Book toBook() {
        List<Chapter> chapters = new ArrayList<>();
        for (Item i : items) {
            List<Paragraph> ps = new ArrayList<>();
            String text = i.text().text();
            List<Integer> starts = i.paragraphStarts();
            for (int k = 0; k < starts.size(); k++) {
                int s = starts.get(k);
                int e = k + 1 < starts.size() ? lineEnd(text, starts.get(k + 1)) : text.length();
                ps.add(new Paragraph(i.id() + ".p" + (k + 1), text.substring(s, e)));
            }
            chapters.add(new Chapter(i.id(), "", ps));
        }
        return new Book(workId, "", chapters);
    }

    private static int lineEnd(String text, int nextStart) {
        int e = nextStart - 1;
        if (e > 0 && text.charAt(e) == '\n' && text.charAt(e - 1) == '\r') {
            e--;
        }
        return e;
    }

    /** The canonical byte span of a citation into {@link #toBook()}. */
    public ItemSpan span(Citation c) {
        Item item = items.stream().filter(i -> i.id().equals(c.chapterId())).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("citation outside the projection"));
        String pid = c.paragraphId();
        int n = Integer.parseInt(pid.substring(pid.lastIndexOf(".p") + 2)) - 1;
        int base = item.paragraphStarts().get(n);
        ByteSpan s = item.text().spanOfUtf16(base + c.start(), base + c.end());
        return new ItemSpan(item.id(), item.text().revision(), s);
    }

    /** Visible item by local ID. */
    public Item item(String localId) {
        for (Item i : items) {
            if (i.id().equals(localId)) {
                return i;
            }
        }
        return null;
    }

    /** Unmodifiable view of the local IDs in order. */
    public List<String> itemIds() {
        return Collections.unmodifiableList(items.stream().map(Item::id).toList());
    }
}
