package org.dynamisengine.literarynlp.text;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Closed word lists used by the rule-based components. They were written for this library from
 * general knowledge of English; none is copied from BookNLP or another project. Every list is
 * lower-case and matched after lower-casing.
 */
public final class Lexicon {
    private Lexicon() {
    }

    /**
     * Grammatical agreement class of a pronoun (he, she, they, it). Since 0.2.0 only pronouns carry one: titles,
     * names, spellings, occupations, kinship and other nouns never establish gender or sex (F3, LIT-002A).
     */
    public enum Gender {
        /** Masculine. */
        MALE,
        /** Feminine. */
        FEMALE,
        /** Plural or group. */
        PLURAL,
        /** Neuter (it). */
        NEUTER,
        /** Not marked. */
        UNKNOWN
    }

    /** Verbs that introduce or tag speech or writing, in inflected forms. */
    public static final Set<String> SPEECH_VERBS = set(
            "said", "says", "say", "asked", "asks", "ask", "replied", "replies", "answered", "answers", "whispered",
            "whispers", "shouted", "shouts", "cried", "cries", "called", "calls", "began", "begins", "murmured",
            "murmurs", "muttered", "mutters", "told", "tells", "promised", "promises", "added", "adds", "continued",
            "continues", "snapped", "warned", "admitted", "agreed", "insisted", "demanded", "explained", "repeated",
            "wrote", "writes", "exclaimed", "observed", "remarked", "protested", "pleaded", "begged", "laughed",
            "sighed", "sobbed", "hissed", "growled", "breathed", "interrupted", "offered", "suggested", "announced",
            "declared", "retorted", "responded", "yelled", "screamed", "groaned", "gasped", "stammered", "ventured",
            "conceded", "went", "cut", "spoke", "speaks");

    /** Speech verbs that only tag speech with a particle ("went on", "cut in"). */
    public static final Map<String, String> SPEECH_PARTICLES = Map.of("went", "on", "cut", "in");

    /**
     * Honorifics and titles that can precede a name. The keys are what matters; since 0.2.0 every value is
     * {@code UNKNOWN}, because a title never establishes gender (F3). The map type is kept for compatibility.
     */
    public static final Map<String, Gender> TITLES = titles();

    /** Kinship and role nouns that can head a mention of a person; every value is {@code UNKNOWN} since 0.2.0 (F3). */
    public static final Map<String, Gender> PERSON_NOUNS = personNouns();

    /** Animal nouns that can head a mention of an individual animal; every value is {@code UNKNOWN} since 0.2.0 (F3). */
    public static final Map<String, Gender> ANIMAL_NOUNS = animalNouns();

    /** Kinship nouns, used for relationship proposals. */
    public static final Set<String> KINSHIP = set("brother", "sister", "father", "mother", "son", "daughter", "husband",
            "wife", "uncle", "aunt", "nephew", "niece", "cousin", "grandfather", "grandmother", "grandson",
            "granddaughter", "widow", "widower", "fiance", "fiancee", "fiancé", "fiancée", "stepfather", "stepmother",
            "stepson", "stepdaughter", "twin");

    /** Personal pronouns with their gender; first and second person map to {@code UNKNOWN}. */
    public static final Map<String, Gender> PRONOUNS = pronouns();

    /** First-person singular pronouns. */
    public static final Set<String> FIRST_PERSON = set("i", "me", "my", "mine", "myself");

    /** Second-person pronouns. */
    public static final Set<String> SECOND_PERSON = set("you", "your", "yours", "yourself", "yourselves", "thee", "thou", "thy");

    /** Determiners and possessives that can open a nominal mention. */
    public static final Set<String> DETERMINERS = set("the", "a", "an", "this", "that", "my", "his", "her", "your", "our",
            "their", "its", "another", "one");

    /** Modifiers that, before a name, suggest a different bearer of the same name. */
    public static final Set<String> DISTINGUISHING_MODIFIERS = set("young", "old", "little", "elder", "younger", "older",
            "other", "second", "big", "small", "junior", "senior");

    /** Capitalised words that are not names when they open a sentence. */
    public static final Set<String> COMMON_CAPITALISED = set(
            "a", "an", "the", "this", "that", "these", "those", "my", "his", "her", "its", "our", "your", "their",
            "i", "he", "she", "it", "we", "you", "they", "me", "him", "us", "them", "who", "whom", "whose", "what",
            "which", "where", "when", "why", "how", "whoever", "whatever", "and", "but", "or", "nor", "so", "yet",
            "for", "if", "though", "although", "because", "since", "until", "unless", "while", "whilst", "as",
            "after", "before", "once", "then", "now", "later", "soon", "still", "even", "only", "just", "also",
            "again", "already", "almost", "always", "never", "often", "sometimes", "perhaps", "maybe", "suddenly",
            "finally", "slowly", "quickly", "afterward", "afterwards", "meanwhile", "halfway", "instead",
            "otherwise", "somehow", "anyway", "at", "in", "on", "by", "with", "without", "within", "from", "to",
            "into", "onto", "upon", "over", "under", "above", "below", "beneath", "beside", "behind", "beyond",
            "across", "through", "near", "far", "outside", "inside", "around", "about", "against", "along",
            "among", "between", "down", "up", "off", "out", "past", "toward", "towards", "of", "there", "here",
            "nobody", "everyone", "everybody", "someone", "somebody", "anyone", "anybody", "nothing", "everything",
            "something", "anything", "none", "no", "not", "yes", "all", "both", "each", "every", "either",
            "neither", "few", "many", "most", "much", "more", "less", "some", "any", "such", "half", "other",
            "another", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "first",
            "second", "third", "last", "next", "oh", "ah", "o", "alas", "well", "dear", "good", "come", "go",
            "let", "look", "listen", "wait", "mind", "bring", "tell", "leave", "stop", "run", "enough", "do",
            "does", "did", "is", "are", "was", "were", "be", "been", "being", "have", "has", "had", "will",
            "would", "could", "should", "shall", "can", "may", "might", "must", "snow", "rain", "wind", "frost",
            "ice", "fog", "mist", "smoke", "fire", "water", "night", "day", "morning", "evening", "afternoon",
            "dawn", "dusk", "noon", "midnight", "winter", "summer", "spring", "autumn", "today", "tonight",
            "tomorrow", "yesterday", "earlier", "behind", "young", "old", "little", "poor", "big", "great",
            "small", "long", "nobody's", "everyone's", "whose", "thank", "thanks", "please", "sorry", "hello",
            "goodbye", "farewell", "heaven", "heavens", "god", "lord", "father", "mother", "sir", "madam",
            "mister", "miss", "missus", "captain", "doctor", "uncle", "aunt", "chapter", "book", "part", "letter",
            "dear", "yours", "ours", "theirs", "mine", "hers", "whereupon", "meanwhile", "instead", "besides",
            "however", "therefore", "thus", "hence", "otherwise", "indeed", "certainly", "surely", "nearly",
            "barely", "hardly", "together", "alone", "arrived", "safely", "mind", "everyone", "half");

    /** Month names. */
    public static final Map<String, Integer> MONTHS = months();

    /** Day names. */
    public static final Set<String> DAYS = set("monday", "tuesday", "wednesday", "thursday", "friday", "saturday",
            "sunday", "mondays", "tuesdays", "wednesdays", "thursdays", "fridays", "saturdays", "sundays");

    /** Language and nationality words that are capitalised but name no one. */
    public static final Set<String> LANGUAGES = set("english", "french", "german", "japanese", "chinese", "spanish",
            "italian", "latin", "greek", "dutch", "portuguese", "russian", "welsh", "scots", "irish", "korean");

    /** Words that, capitalised before a name, mark a place. */
    public static final Set<String> PLACE_PREFIXES = set("mount", "mt.", "port", "lake", "river", "cape", "fort",
            "glen", "castle", "bay", "isle", "loch", "vale", "saint");

    /** Capitalised nouns that, followed by a number, are not era names ("Room 4", "Chapter 3"). */
    public static final Set<String> NUMBERED_NOUNS = set("room", "chapter", "book", "page", "number", "no.", "platform",
            "gate", "house", "street", "row", "pier", "berth", "box", "section", "part", "volume", "act", "scene",
            "table", "station", "line", "track", "door", "level", "floor");

    /** Prepositions that put the following name in a place role. */
    public static final Set<String> LOCATIVE = set("in", "at", "to", "from", "toward", "towards", "into", "near",
            "beyond", "through", "across", "outside", "inside", "past", "via", "around", "over", "of");

    /** Negators within a clause. */
    public static final Set<String> NEGATORS = set("not", "n't", "never", "no", "none", "nothing", "neither", "nor", "nobody");

    /** Epistemic hedges marking speculation. */
    public static final Set<String> HEDGES = set("perhaps", "maybe", "possibly", "probably", "apparently",
            "seemingly", "presumably", "supposedly", "might", "may", "must", "seemed", "seems", "appeared",
            "appears", "likely");

    /** Abbreviations that keep their full stop and never end a sentence. */
    public static final Set<String> TITLE_ABBREVIATIONS = set("mr", "mrs", "ms", "mx", "dr", "st", "capt", "prof", "mt",
            "lt", "col", "gen", "rev", "sgt", "hon", "fr", "sr", "jr", "messrs", "mme", "mlle", "esq", "gov", "cpl",
            "maj", "adm", "cmdr", "insp", "supt", "rt", "ft", "pt");

    /** Abbreviations that keep their full stop but may end a sentence. */
    public static final Set<String> OTHER_ABBREVIATIONS = set("etc", "vs", "viz", "cf", "approx", "ibid", "ca", "inc", "ltd", "co");

    /**
     * Abbreviations that introduce a number ("No. 7", "Mk. IV", "Vol. 2"). They keep their full stop, and do not
     * end a sentence, only when a numeral follows; "no" only before digits, so "No. I won't." still splits.
     */
    public static final Set<String> NUMBER_ABBREVIATIONS = set("no", "nos", "mk", "vol", "vols", "fig", "figs", "op",
            "pp");

    /** Word-initial elisions written with a leading apostrophe. */
    public static final Set<String> ELISIONS = set("tis", "twas", "twere", "twill", "twould", "em", "til", "cause",
            "neath", "gainst", "n", "round", "bout", "ere");

    /** Words before which a clitic {@code 's} stays attached because it means "is", "has" or "us". */
    public static final Set<String> KEEP_S = set("it", "he", "she", "that", "there", "here", "what", "who", "where",
            "how", "let", "when", "why", "this", "everyone", "everybody", "nobody", "somebody", "someone", "something",
            "nothing", "everything", "one");

    private static Set<String> set(String... words) {
        return Set.copyOf(new java.util.HashSet<>(java.util.Arrays.asList(words)));
    }

    /** Lower-case form for lexicon lookup. */
    public static String key(String word) {
        return word.toLowerCase(Locale.ROOT).replace('\u2019', '\'');
    }

    private static Map<String, Gender> titles() {
        Map<String, Gender> m = new HashMap<>();
        // Titles only. 0.1.0 read gender from the first two groups of this list; 0.2.0 reads none (F3).
        for (String t : new String[] {"mr", "mr.", "mister", "sir", "lord", "master", "uncle", "king", "prince", "duke",
                "count", "baron", "emperor", "monsieur", "signor", "señor", "senor", "herr", "brother", "father",
                "mrs", "mrs.", "missus", "ms", "ms.", "miss", "mx", "mx.", "lady", "madam", "madame", "mistress",
                "aunt", "auntie", "queen", "princess", "duchess", "countess", "baroness", "empress", "mademoiselle",
                "mlle", "mlle.", "mme", "mme.", "signora", "señora", "senora", "frau", "sister", "mother", "dame",
                "dr", "dr.", "doctor", "capt", "capt.", "captain", "professor", "prof", "prof.",
                "lt", "lt.", "lieutenant", "colonel", "col", "col.", "general", "gen", "gen.", "sergeant", "sgt", "sgt.",
                "reverend", "rev", "rev.", "judge", "saint", "st", "st.", "admiral", "commander", "major", "governor",
                "mayor", "sheriff", "constable", "inspector", "officer", "granny", "grandpa", "grandma", "old"}) {
            m.put(t, Gender.UNKNOWN);
        }
        m.remove("old");
        return unmarked(m);
    }

    private static Map<String, Gender> personNouns() {
        Map<String, Gender> m = new HashMap<>();
        // Two historical word groups (0.1.0 read gender from them; 0.2.0 does not) and the unmarked nouns.
        String[] first = {"man", "boy", "brother", "father", "son", "husband", "uncle", "nephew", "grandfather", "grandson",
                "widower", "ferryman", "fisherman", "gentleman", "king", "prince", "lord", "monk", "priest", "landlord",
                "stableboy", "fiance", "fiancé", "stepfather", "stepson", "bridegroom", "groom", "lad", "fellow",
                "ostler", "boatman", "waterman", "watchman", "nobleman", "horseman", "huntsman", "postman", "milkman",
                "sir", "master", "duke", "earl", "baron"};
        String[] second = {"woman", "girl", "sister", "mother", "daughter", "wife", "aunt", "niece", "grandmother",
                "granddaughter", "widow", "lady", "queen", "princess", "nun", "landlady", "maid", "hostess", "mistress",
                "fiancee", "fiancée", "stepmother", "stepdaughter", "bride", "lass", "matron", "duchess", "countess",
                "seamstress", "washerwoman", "governess", "actress", "waitress", "midwife"};
        String[] unmarked = {"child", "stranger", "innkeeper", "cook", "harbourmaster", "harbormaster", "pedlar", "peddler",
                "carter", "merchant", "soldier", "sailor", "captain", "farmer", "servant", "clerk", "guard", "driver",
                "pilot", "doctor", "physician", "nurse", "smith", "blacksmith", "baker", "butcher", "miller", "shepherd",
                "hunter", "traveller", "traveler", "visitor", "guest", "host", "mapmaker", "surveyor", "cousin", "twin",
                "friend", "neighbour", "neighbor", "messenger", "courier", "porter", "keeper", "gardener", "teacher",
                "student", "scholar", "judge", "magistrate", "officer", "constable", "inspector", "thief", "beggar",
                "pilgrim", "monarch", "ruler", "healer", "herbalist", "apprentice", "scribe", "steward", "tailor",
                "weaver", "potter", "mason", "carpenter", "sentry", "warden", "jailer", "gaoler", "ferry-keeper",
                "boy", "orphan", "infant", "baby", "elder", "widow", "admiral", "governor", "mayor", "boatswain",
                "helmsman", "navigator", "lookout", "deckhand", "cabin-boy", "crewman", "passenger", "customer",
                "patient", "prisoner", "captive", "rider", "walker", "speaker", "writer", "reader", "poet", "painter",
                "musician", "singer", "dancer", "player", "fisher", "trader", "dealer", "lawyer", "banker",
                "accountant", "bookkeeper", "secretary", "landowner", "tenant", "lodger", "boarder", "occupant"};
        for (String[] words : new String[][] {first, second, unmarked}) {
            for (String w : words) {
                m.put(w, Gender.UNKNOWN);
            }
        }
        return unmarked(m);
    }

    private static Map<String, Gender> animalNouns() {
        Map<String, Gender> m = new HashMap<>();
        for (String w : new String[] {"horse", "pony", "dog", "hound", "puppy", "cat", "kitten", "mule", "donkey", "ox",
                "goat", "sheep", "lamb", "pig", "crow", "raven", "owl", "hawk", "falcon", "fox", "wolf", "bear", "deer",
                "hare", "rabbit", "gull", "parrot", "mouse", "rat", "colt", "foal", "terrier", "spaniel", "mastiff",
                "cockerel", "goose", "swan", "heron", "magpie", "jackdaw", "monkey", "camel", "elephant", "tiger"}) {
            m.put(w, Gender.UNKNOWN);
        }
        for (String w : new String[] {"mare", "filly", "cow", "ewe", "hen", "vixen", "doe", "sow", "bitch", "nanny",
                "stallion", "gelding", "bull", "ram", "rooster", "cock", "stag", "boar", "billy", "tomcat"}) {
            m.put(w, Gender.UNKNOWN);
        }
        return unmarked(m);
    }

    /** The same words, none marked: the word lists stay, the gender assignment goes (F3). */
    private static Map<String, Gender> unmarked(Map<String, Gender> m) {
        Map<String, Gender> out = new java.util.TreeMap<>();
        m.keySet().forEach(k -> out.put(k, Gender.UNKNOWN));
        return java.util.Collections.unmodifiableMap(out);
    }

    private static Map<String, Gender> pronouns() {
        Map<String, Gender> m = new HashMap<>();
        for (String w : new String[] {"he", "him", "his", "himself"}) {
            m.put(w, Gender.MALE);
        }
        for (String w : new String[] {"she", "her", "hers", "herself"}) {
            m.put(w, Gender.FEMALE);
        }
        for (String w : new String[] {"they", "them", "their", "theirs", "themselves", "we", "us", "our", "ours", "ourselves"}) {
            m.put(w, Gender.PLURAL);
        }
        for (String w : new String[] {"i", "me", "my", "mine", "myself", "you", "your", "yours", "yourself", "thee", "thou", "thy"}) {
            m.put(w, Gender.UNKNOWN);
        }
        return Map.copyOf(m);
    }

    private static Map<String, Integer> months() {
        String[] names = {"january", "february", "march", "april", "may", "june", "july", "august", "september",
                "october", "november", "december"};
        Map<String, Integer> m = new HashMap<>();
        for (int i = 0; i < names.length; i++) {
            m.put(names[i], i + 1);
        }
        String[] abbrev = {"jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec"};
        for (int i = 0; i < abbrev.length; i++) {
            m.putIfAbsent(abbrev[i] + ".", i + 1);
        }
        m.put("sept.", 9);
        return Map.copyOf(m);
    }
}
