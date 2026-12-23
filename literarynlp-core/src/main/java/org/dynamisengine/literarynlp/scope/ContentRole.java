package org.dynamisengine.literarynlp.scope;

import java.util.Set;
import java.util.regex.Pattern;

/**
 * Content roles: a controlled vocabulary of stable wire names plus namespaced extensions
 * ({@code x-<name>}). An extension never carries semantic authority: it is treated as non-prose.
 */
public final class ContentRole {
    /** Narrative prose: the only role a first reading reads by default. */
    public static final String PROSE = "prose";
    /** Author's note. */
    public static final String NOTE = "note";
    /** Research material. */
    public static final String RESEARCH = "research";
    /** Outline. */
    public static final String OUTLINE = "outline";
    /** Synopsis. */
    public static final String SYNOPSIS = "synopsis";
    /** Front matter. */
    public static final String FRONT_MATTER = "front-matter";
    /** Back matter. */
    public static final String BACK_MATTER = "back-matter";

    /** Every defined role. */
    public static final Set<String> DEFINED = Set.of(PROSE, NOTE, RESEARCH, OUTLINE, SYNOPSIS, FRONT_MATTER, BACK_MATTER);
    private static final Pattern EXTENSION = Pattern.compile("x-[a-z0-9][a-z0-9-]{0,62}");

    private ContentRole() {
    }

    /** True for a defined role or a well-formed extension. */
    public static boolean isValid(String role) {
        return role != null && (DEFINED.contains(role) || EXTENSION.matcher(role).matches());
    }
}
