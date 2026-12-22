package org.dynamisengine.literarynlp.source;

/** Identifier rules shared by books, chapters and paragraphs. */
final class Ids {
    private Ids() {
    }

    static void requireValid(String id, String what) {
        if (id == null || id.isEmpty()) {
            throw new IllegalArgumentException(what + " id must not be empty");
        }
        if (id.length() > 200) {
            throw new IllegalArgumentException(what + " id longer than 200 characters");
        }
        for (int i = 0; i < id.length(); i++) {
            char c = id.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')
                    || c == '.' || c == '-' || c == '_' || c == ':';
            if (!ok) {
                throw new IllegalArgumentException(what + " id '" + id + "' may only contain ASCII letters, digits and . - _ :");
            }
        }
    }
}
