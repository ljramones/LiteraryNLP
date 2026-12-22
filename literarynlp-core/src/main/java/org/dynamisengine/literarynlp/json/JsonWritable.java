package org.dynamisengine.literarynlp.json;

/** A value that knows its own JSON form: maps, lists and scalars as understood by {@link Json}. */
public interface JsonWritable {
    /** The JSON form of this value. */
    Object toJson();
}
