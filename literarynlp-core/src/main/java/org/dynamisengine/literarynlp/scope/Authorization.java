package org.dynamisengine.literarynlp.scope;

/** SRC-01 authorization of an item for readers. */
public enum Authorization {
    /** May be read within a scope that reaches it. */
    INCLUDED,
    /** Never reaches a reader; invisible unless a gap is explicitly permitted. */
    WITHHELD
}
