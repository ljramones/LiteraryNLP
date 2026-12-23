package org.dynamisengine.literarynlp.scope;

/** SRC-01 writing state of an item, recorded independently of authorization and processing. */
public enum Composition {
    /** Finished prose. */
    WRITTEN,
    /** Prose in progress; readable, labelled partial. */
    PARTIAL,
    /** A known place with no prose yet. */
    UNWRITTEN,
    /** Planned material with no prose; only a visible gap may reach a reader. */
    PLANNED,
    /** An alternative version not selected for this reading. */
    ALTERNATIVE,
    /** Abandoned material. */
    ABANDONED;

    /** True when the item has prose a reader can be given. */
    public boolean hasProse() {
        return this == WRITTEN || this == PARTIAL;
    }
}
