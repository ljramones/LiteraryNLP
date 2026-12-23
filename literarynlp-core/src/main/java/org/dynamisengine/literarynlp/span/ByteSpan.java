package org.dynamisengine.literarynlp.span;

/**
 * K3 half-open UTF-8 byte range {@code [start, end)}. Empty spans are allowed (an insertion point).
 *
 * @param start first byte, inclusive
 * @param end   end byte, exclusive
 */
public record ByteSpan(int start, int end) implements Comparable<ByteSpan> {

    /** Rejects negative or inverted ranges. */
    public ByteSpan {
        if (start < 0 || end < start) {
            throw new IllegalArgumentException("invalid byte span [" + start + "," + end + ")");
        }
    }

    /** Length in bytes. */
    public int length() {
        return end - start;
    }

    /** True when the spans share at least one byte. */
    public boolean overlaps(ByteSpan o) {
        return start < o.end && o.start < end;
    }

    /** True when {@code o} lies within this span. */
    public boolean contains(ByteSpan o) {
        return start <= o.start && o.end <= end;
    }

    @Override
    public int compareTo(ByteSpan o) {
        return start != o.start ? Integer.compare(start, o.start) : Integer.compare(end, o.end);
    }

    @Override
    public String toString() {
        return "[" + start + "," + end + ")";
    }
}
