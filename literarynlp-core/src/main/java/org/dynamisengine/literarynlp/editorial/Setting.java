package org.dynamisengine.literarynlp.editorial;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.dynamisengine.literarynlp.json.Json;

/**
 * The author's story bible: calendar, places, travel times, approved spellings and aliases. It is
 * author knowledge. Editorial checks and the retrospective reading may use it; first-reading
 * journals never receive it.
 *
 * @param calendar          calendar of dates in the text, e.g. {@code GREGORIAN}; null when unstated
 * @param places            known places
 * @param travel            minimum travel times between places
 * @param approvedSpellings spellings the author has approved
 * @param approvedAliases   alias to canonical name pairs the author has approved
 * @param approvedVariants  pairs of spellings the author uses deliberately for different names
 */
public record Setting(String calendar, List<Place> places, List<Route> travel, List<String> approvedSpellings,
                      List<Alias> approvedAliases, List<List<String>> approvedVariants) {

    /** Schema name of the JSON form. */
    public static final String SCHEMA = "literarynlp.setting.v1";

    /** An empty setting: nothing known. */
    public static final Setting EMPTY = new Setting(null, List.of(), List.of(), List.of(), List.of(), List.of());

    /**
     * A place.
     *
     * @param name       name as written
     * @param hemisphere NORTH or SOUTH, or null
     * @param climate    e.g. TEMPERATE, ALPINE, TROPICAL, or null
     * @param features   e.g. PERENNIAL_SNOW_ON_SUMMIT
     */
    public record Place(String name, String hemisphere, String climate, List<String> features) {
        /** Defensive copy. */
        public Place {
            features = List.copyOf(features);
        }
    }

    /**
     * A minimum travel time.
     *
     * @param from          start
     * @param to            destination
     * @param minimumDays   shortest possible journey in days
     * @param mode          how ("road", "sea")
     * @param bidirectional whether it also applies from {@code to} to {@code from}
     */
    public record Route(String from, String to, int minimumDays, String mode, boolean bidirectional) {
    }

    /**
     * An approved alias.
     *
     * @param alias     the alias as written ("Old Crow")
     * @param canonical the canonical name ("Arthur Hale")
     */
    public record Alias(String alias, String canonical) {
    }

    /** Defensive copies. */
    public Setting {
        places = List.copyOf(places);
        travel = List.copyOf(travel);
        approvedSpellings = List.copyOf(approvedSpellings);
        approvedAliases = List.copyOf(approvedAliases);
        List<List<String>> v = new ArrayList<>();
        for (List<String> pair : approvedVariants) {
            v.add(List.copyOf(pair));
        }
        approvedVariants = List.copyOf(v);
    }

    /** Reads a setting file (strict UTF-8 JSON). */
    public static Setting read(Path path) throws IOException {
        return fromJson(Json.parseObject(new String(Files.readAllBytes(path), StandardCharsets.UTF_8)));
    }

    /** Reads the JSON form. */
    public static Setting fromJson(Map<String, Object> m) {
        List<Place> places = new ArrayList<>();
        for (Map<String, Object> p : Json.objects(m, "places")) {
            places.add(new Place(Json.str(p, "name"), Json.str(p, "hemisphere", null), Json.str(p, "climate", null),
                    Json.strings(p, "features")));
        }
        List<Route> routes = new ArrayList<>();
        for (Map<String, Object> r : Json.objects(m, "travel")) {
            routes.add(new Route(Json.str(r, "from"), Json.str(r, "to"), Json.integer(r, "minimumDays"),
                    Json.str(r, "mode", null), Json.bool(r, "bidirectional", true)));
        }
        List<Alias> aliases = new ArrayList<>();
        for (Map<String, Object> a : Json.objects(m, "approvedAliases")) {
            aliases.add(new Alias(Json.str(a, "alias"), Json.str(a, "canonical")));
        }
        List<List<String>> variants = new ArrayList<>();
        Object raw = m.get("approvedVariants");
        if (raw instanceof List<?> list) {
            for (Object o : list) {
                if (o instanceof List<?> pair) {
                    List<String> forms = new ArrayList<>();
                    for (Object f : pair) {
                        forms.add(String.valueOf(f));
                    }
                    variants.add(forms);
                } else if (o instanceof Map<?, ?> obj && obj.get("forms") instanceof List<?> forms) {
                    List<String> fs = new ArrayList<>();
                    for (Object f : forms) {
                        fs.add(String.valueOf(f));
                    }
                    variants.add(fs);
                }
            }
        }
        return new Setting(Json.str(m, "calendar", null), places, routes, Json.strings(m, "approvedSpellings"),
                aliases, variants);
    }

    /** Finds a place by name, comparing NFC and case-insensitively. */
    public Optional<Place> place(String name) {
        String key = fold(name);
        for (Place p : places) {
            if (fold(p.name()).equals(key)) {
                return Optional.of(p);
            }
        }
        return Optional.empty();
    }

    /** The minimum travel time between two places, if the setting states one. */
    public Optional<Route> route(String from, String to) {
        for (Route r : travel) {
            if (fold(r.from()).equals(fold(from)) && fold(r.to()).equals(fold(to))
                    || r.bidirectional() && fold(r.from()).equals(fold(to)) && fold(r.to()).equals(fold(from))) {
                return Optional.of(r);
            }
        }
        return Optional.empty();
    }

    /** Whether a spelling is approved (NFC, case-sensitive). */
    public boolean isApproved(String form) {
        String n = Normalizer.normalize(form, Normalizer.Form.NFC);
        for (String s : approvedSpellings) {
            if (Normalizer.normalize(s, Normalizer.Form.NFC).equals(n)) {
                return true;
            }
        }
        return false;
    }

    /** Whether two forms are an approved deliberate variant pair. */
    public boolean isApprovedVariant(String a, String b) {
        String na = Normalizer.normalize(a, Normalizer.Form.NFC);
        String nb = Normalizer.normalize(b, Normalizer.Form.NFC);
        for (List<String> pair : approvedVariants) {
            List<String> n = new ArrayList<>();
            for (String s : pair) {
                n.add(Normalizer.normalize(s, Normalizer.Form.NFC));
            }
            if (n.contains(na) && n.contains(nb)) {
                return true;
            }
        }
        return false;
    }

    public static String fold(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFC).toLowerCase(Locale.ROOT).trim();
    }
}
