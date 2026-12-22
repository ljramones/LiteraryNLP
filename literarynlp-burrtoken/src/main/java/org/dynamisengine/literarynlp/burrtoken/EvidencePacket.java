package org.dynamisengine.literarynlp.burrtoken;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.json.JsonWritable;
import org.dynamisengine.literarynlp.source.Evidence;

/**
 * Ranked evidence fitted to a model-token budget, built by {@link EvidencePackets}.
 *
 * <p>{@link #text()} is exactly what fits: the rendered included items joined by {@link EvidencePackets#SEPARATOR}.
 * When budgeting is available, its exact token count is {@link Budgeted#totalTokens()}, never more than
 * {@link #maxTokens()}. Items are whole: an item is in {@link #text()} completely or not at all. When budgeting is
 * unavailable nothing is included, every item is {@link Status#NOT_BUDGETED}, and {@link #budget()} says why.
 *
 * @param maxTokens the budget the packet was fitted to
 * @param budget    the tokenizer and exact total, or why budgeting was unavailable
 * @param items     every input item, in rank order, with its status
 * @param text      the packet text: the included items only
 */
public record EvidencePacket(int maxTokens, Budget budget, List<Item> items, String text) implements JsonWritable {

    /** Validates and copies. */
    public EvidencePacket {
        if (maxTokens < 0) {
            throw new IllegalArgumentException("negative token budget");
        }
        Objects.requireNonNull(budget, "budget");
        Objects.requireNonNull(text, "text");
        items = List.copyOf(items);
    }

    /** Whether the token budget was applied. */
    public sealed interface Budget permits Budgeted, Unbudgeted {
    }

    /**
     * Budgeting was applied with an exact tokenizer.
     *
     * @param tokenizerId identity of the tokenizer every count came from
     * @param totalTokens exact token count of {@link EvidencePacket#text()}
     */
    public record Budgeted(String tokenizerId, int totalTokens) implements Budget {
        /** Null check. */
        public Budgeted {
            Objects.requireNonNull(tokenizerId, "tokenizerId");
        }
    }

    /**
     * Token budgeting was unavailable, so nothing was included.
     *
     * @param reason why no exact count was possible
     */
    public record Unbudgeted(String reason) implements Budget {
        /** Null check. */
        public Unbudgeted {
            Objects.requireNonNull(reason, "reason");
        }
    }

    /** What happened to an item. */
    public enum Status {
        /** In the packet, whole. */
        INCLUDED,
        /** The first item that would have taken the packet over budget; left out whole. */
        OVER_BUDGET,
        /** Ranked below an item that did not fit; left out so the packet stays a prefix of the ranking. */
        AFTER_CUTOFF,
        /** Its text could not be counted exactly (see the note); left out. */
        UNCOUNTABLE,
        /** Token budgeting was unavailable for the whole packet; nothing was included. */
        NOT_BUDGETED
    }

    /**
     * One ranked evidence item.
     *
     * @param rank        zero-based position in the ranking
     * @param evidence    the evidence, with its exact citation
     * @param rendered    the text that represents it in a packet
     * @param tokens      exact token count of {@code rendered} on its own, when it could be counted
     * @param addedTokens how much the packet total rose (or would have risen) by adding it, separator included;
     *                    present for {@link Status#INCLUDED} and {@link Status#OVER_BUDGET} items
     * @param status      what happened to it
     * @param note        plain-English detail, empty when there is none
     */
    public record Item(int rank, Evidence evidence, String rendered, OptionalInt tokens, OptionalInt addedTokens,
                       Status status, String note) implements JsonWritable {
        /** Null checks. */
        public Item {
            Objects.requireNonNull(evidence, "evidence");
            Objects.requireNonNull(rendered, "rendered");
            Objects.requireNonNull(tokens, "tokens");
            Objects.requireNonNull(addedTokens, "addedTokens");
            Objects.requireNonNull(status, "status");
            Objects.requireNonNull(note, "note");
        }

        @Override
        public Object toJson() {
            Map<String, Object> m = Json.obj();
            m.put("rank", rank);
            m.put("status", status.name());
            if (tokens.isPresent()) {
                m.put("tokens", tokens.getAsInt());
            }
            if (addedTokens.isPresent()) {
                m.put("addedTokens", addedTokens.getAsInt());
            }
            if (!note.isEmpty()) {
                m.put("note", note);
            }
            m.put("rendered", rendered);
            m.put("evidence", evidence.toJson());
            return m;
        }
    }

    /** The included items, in rank order. */
    public List<Item> included() {
        return items.stream().filter(i -> i.status() == Status.INCLUDED).toList();
    }

    /** The items left out, in rank order. */
    public List<Item> dropped() {
        return items.stream().filter(i -> i.status() != Status.INCLUDED).toList();
    }

    /** True when the budget was applied with an exact tokenizer. */
    public boolean budgetAvailable() {
        return budget instanceof Budgeted;
    }

    /** The exact token count of {@link #text()}, when budgeting was available. */
    public OptionalInt totalTokens() {
        return budget instanceof Budgeted b ? OptionalInt.of(b.totalTokens()) : OptionalInt.empty();
    }

    /** The tokenizer every count came from, when budgeting was available. */
    public Optional<String> tokenizerId() {
        return budget instanceof Budgeted b ? Optional.of(b.tokenizerId()) : Optional.empty();
    }

    @Override
    public Object toJson() {
        Map<String, Object> m = Json.obj();
        m.put("maxTokens", maxTokens);
        Map<String, Object> b = Json.obj();
        switch (budget) {
            case Budgeted x -> {
                b.put("available", true);
                b.put("tokenizerId", x.tokenizerId());
                b.put("totalTokens", x.totalTokens());
            }
            case Unbudgeted x -> {
                b.put("available", false);
                b.put("reason", x.reason());
            }
        }
        m.put("budget", b);
        m.put("items", items.stream().map(Item::toJson).toList());
        m.put("text", text);
        return m;
    }
}
