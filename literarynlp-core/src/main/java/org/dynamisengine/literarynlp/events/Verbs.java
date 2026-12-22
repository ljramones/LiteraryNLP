package org.dynamisengine.literarynlp.events;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * A closed English verb lexicon: inflected forms of common narrative verbs mapped to their lemma,
 * with the classes the event rules need. Written for this library from general knowledge.
 */
public final class Verbs {
    private Verbs() {
    }

    /** Inflected form to lemma. */
    public static final Map<String, String> LEMMA = lemmas();

    /** Perception: the subject witnesses the object. */
    public static final Set<String> PERCEPTION = Set.of("see", "watch", "notice", "glimpse", "observe", "spot",
            "hear", "overhear", "smell", "witness", "behold", "spy");

    /** Hearing, which becomes hearsay when followed by a report ("heard that", "heard from"). */
    public static final Set<String> HEARING = Set.of("hear", "overhear", "learn");

    /** Memory: events in the complement are recollections. */
    public static final Set<String> MEMORY = Set.of("remember", "recall", "recollect", "remind");

    /** Belief and conjecture: events in the complement are speculative. */
    public static final Set<String> BELIEF = Set.of("believe", "think", "suppose", "suspect", "fear", "guess",
            "imagine", "doubt", "wonder", "assume", "reckon");

    /** Report verbs: a "that" complement is reported speech. */
    public static final Set<String> REPORT = Set.of("say", "tell", "write", "report", "claim", "insist", "swear",
            "explain", "announce", "whisper", "admit", "hear", "learn");

    /** Motion verbs used for travel checks: departure. */
    public static final Set<String> DEPART = Set.of("leave", "depart", "quit", "flee", "sail");

    /** Motion verbs used for travel checks: arrival. */
    public static final Set<String> ARRIVE = Set.of("reach", "arrive", "return", "land", "enter");

    /** Auxiliaries and adverbs that may sit between a subject and its verb. */
    public static final Set<String> AUXILIARIES = Set.of("had", "has", "have", "did", "does", "do", "was", "were",
            "is", "are", "would", "could", "should", "might", "may", "must", "will", "shall", "can", "not", "n't",
            "never", "still", "also", "then", "already", "just", "once", "always", "often", "soon", "even", "only",
            "almost", "nearly", "hardly", "barely", "really", "slowly", "quickly", "finally", "suddenly", "quietly",
            "been", "be", "being", "to", "'d", "'ll", "ever", "simply", "certainly", "surely", "perhaps", "probably",
            "possibly", "maybe", "at", "last");

    /** Modal auxiliaries marking speculation. */
    public static final Set<String> SPECULATIVE_MODALS = Set.of("might", "may", "could", "must");

    /** Auxiliaries marking the future. */
    public static final Set<String> FUTURE = Set.of("will", "shall", "'ll");

    private static Map<String, String> lemmas() {
        Map<String, String> m = new HashMap<>();
        String[][] irregular = {
            {"see", "saw", "seen", "sees", "seeing"}, {"hear", "heard", "hears", "hearing"},
            {"take", "took", "taken", "takes", "taking"}, {"leave", "left", "leaves", "leaving"},
            {"go", "went", "gone", "goes", "going"}, {"come", "came", "comes", "coming"},
            {"tell", "told", "tells", "telling"}, {"say", "said", "says", "saying"},
            {"speak", "spoke", "spoken", "speaks", "speaking"}, {"write", "wrote", "written", "writes", "writing"},
            {"meet", "met", "meets", "meeting"}, {"bring", "brought", "brings", "bringing"},
            {"keep", "kept", "keeps", "keeping"}, {"find", "found", "finds", "finding"},
            {"know", "knew", "known", "knows", "knowing"}, {"think", "thought", "thinks", "thinking"},
            {"stand", "stood", "stands", "standing"}, {"sit", "sat", "sits", "sitting"},
            {"set", "sets", "setting"}, {"put", "puts", "putting"}, {"let", "lets", "letting"},
            {"run", "ran", "runs", "running"}, {"ride", "rode", "ridden", "rides", "riding"},
            {"fall", "fell", "fallen", "falls", "falling"}, {"lie", "lay", "lain", "lies", "lying"},
            {"burn", "burned", "burnt", "burns", "burning"}, {"hold", "held", "holds", "holding"},
            {"give", "gave", "given", "gives", "giving"}, {"get", "got", "gotten", "gets", "getting"},
            {"make", "made", "makes", "making"}, {"feel", "felt", "feels", "feeling"},
            {"lose", "lost", "loses", "losing"}, {"send", "sent", "sends", "sending"},
            {"buy", "bought", "buys", "buying"}, {"sell", "sold", "sells", "selling"},
            {"fight", "fought", "fights", "fighting"}, {"catch", "caught", "catches", "catching"},
            {"teach", "taught", "teaches", "teaching"}, {"build", "built", "builds", "building"},
            {"drink", "drank", "drunk", "drinks", "drinking"}, {"eat", "ate", "eaten", "eats", "eating"},
            {"sleep", "slept", "sleeps", "sleeping"}, {"wake", "woke", "woken", "wakes", "waking"},
            {"swim", "swam", "swum", "swims", "swimming"}, {"sing", "sang", "sung", "sings", "singing"},
            {"begin", "began", "begun", "begins", "beginning"}, {"break", "broke", "broken", "breaks", "breaking"},
            {"choose", "chose", "chosen", "chooses"}, {"drive", "drove", "driven", "drives", "driving"},
            {"fly", "flew", "flown", "flies", "flying"}, {"forget", "forgot", "forgotten", "forgets"},
            {"freeze", "froze", "frozen", "freezes"}, {"hide", "hid", "hidden", "hides", "hiding"},
            {"rise", "rose", "risen", "rises", "rising"}, {"shake", "shook", "shaken", "shakes"},
            {"steal", "stole", "stolen", "steals"}, {"strike", "struck", "strikes", "striking"},
            {"swear", "swore", "sworn", "swears"}, {"throw", "threw", "thrown", "throws", "throwing"},
            {"wear", "wore", "worn", "wears", "wearing"}, {"win", "won", "wins", "winning"},
            {"read", "reads", "reading"}, {"lead", "led", "leads", "leading"}, {"feed", "fed", "feeds", "feeding"},
            {"flee", "fled", "flees", "fleeing"}, {"shut", "shuts", "shutting"}, {"cut", "cuts", "cutting"},
            {"hit", "hits", "hitting"}, {"pay", "paid", "pays", "paying"}, {"lay", "laid", "lays", "laying"},
            {"sweep", "swept", "sweeps", "sweeping"}, {"weep", "wept", "weeps", "weeping"},
            {"bear", "bore", "borne", "bears"}, {"tear", "tore", "torn", "tears"}, {"grow", "grew", "grown", "grows"},
            {"draw", "drew", "drawn", "draws"}, {"blow", "blew", "blown", "blows"}, {"hang", "hung", "hangs"},
            {"spend", "spent", "spends"}, {"lend", "lent", "lends"}, {"seek", "sought", "seeks"},
            {"understand", "understood", "understands"}, {"mean", "meant", "means"}, {"dig", "dug", "digs"},
            {"spy", "spied", "spies"}, {"cry", "cried", "cries", "crying"}, {"die", "died", "dies", "dying"},
            {"carry", "carried", "carries", "carrying"}, {"marry", "married", "marries"},
            {"hurry", "hurried", "hurries"}, {"worry", "worried", "worries"}, {"bury", "buried", "buries"},
            {"try", "tried", "tries", "trying"}, {"reply", "replied", "replies"}, {"deny", "denied", "denies"},
            {"stare", "stared", "stares", "staring"}, {"drown", "drowned", "drowns", "drowning"},
            {"arrive", "arrived", "arrives", "arriving"}, {"argue", "argued", "argues", "arguing"},
            {"move", "moved", "moves"}, {"close", "closed", "closes"}, {"believe", "believed", "believes"},
            {"suppose", "supposed", "supposes"}, {"notice", "noticed", "notices"}, {"promise", "promised", "promises"},
            {"lose", "lost"}, {"leave", "left"}, {"live", "lived", "lives"}, {"love", "loved", "loves"},
            {"hope", "hoped", "hopes"}, {"wave", "waved", "waves"}, {"smile", "smiled", "smiles"},
            {"glimpse", "glimpsed", "glimpses"}, {"observe", "observed", "observes"}, {"recognise", "recognised"},
            {"recognize", "recognized"}, {"realise", "realised"}, {"realize", "realized"}, {"use", "used", "uses"},
            {"wade", "waded"}, {"climb", "climbed", "climbs", "climbing"}, {"wait", "waited", "waits", "waiting"},
            {"mourn", "mourned", "mourns"}, {"brush", "brushed", "brushes", "brushing"},
            {"push", "pushed", "pushes"}, {"watch", "watched", "watches", "watching"},
            {"reach", "reached", "reaches", "reaching"}, {"ask", "asked", "asks", "asking"},
            {"stamp", "stamped", "stamps"}, {"laugh", "laughed", "laughs"}, {"lift", "lifted", "lifts"},
            {"remember", "remembered", "remembers"}, {"recall", "recalled", "recalls"},
            {"shout", "shouted", "shouts"}, {"whisper", "whispered", "whispers"}, {"answer", "answered", "answers"},
            {"want", "wanted", "wants"}, {"finish", "finished", "finishes"}, {"open", "opened", "opens"},
            {"return", "returned", "returns", "returning"}, {"depart", "departed", "departs"},
            {"enter", "entered", "enters"}, {"land", "landed", "lands"}, {"sail", "sailed", "sails", "sailing"},
            {"travel", "travelled", "traveled", "travels", "travelling", "traveling"}, {"cross", "crossed", "crosses"},
            {"visit", "visited", "visits"}, {"kill", "killed", "kills"}, {"save", "saved", "saves"},
            {"rescue", "rescued", "rescues"}, {"help", "helped", "helps"}, {"hand", "handed", "hands"},
            {"pull", "pulled", "pulls"}, {"turn", "turned", "turns"}, {"walk", "walked", "walks", "walking"},
            {"look", "looked", "looks", "looking"}, {"listen", "listened", "listens"}, {"call", "called", "calls"},
            {"kiss", "kissed", "kisses"}, {"miss", "missed", "misses"}, {"pass", "passed", "passes"},
            {"fetch", "fetched", "fetches"}, {"touch", "touched", "touches"}, {"search", "searched", "searches"},
            {"follow", "followed", "follows"}, {"guard", "guarded", "guards"}, {"lock", "locked", "locks"},
            {"unlock", "unlocked", "unlocks"}, {"post", "posted", "posts"}, {"sign", "signed", "signs"},
            {"count", "counted", "counts"}, {"check", "checked", "checks"}, {"learn", "learned", "learnt", "learns"},
            {"stay", "stayed", "stays"}, {"play", "played", "plays"}, {"pray", "prayed", "prays"},
            {"obey", "obeyed", "obeys"}, {"fear", "feared", "fears"}, {"doubt", "doubted", "doubts"},
            {"guess", "guessed", "guesses"}, {"wonder", "wondered", "wonders"}, {"suspect", "suspected", "suspects"},
            {"imagine", "imagined", "imagines"}, {"claim", "claimed", "claims"}, {"report", "reported", "reports"},
            {"insist", "insisted", "insists"}, {"admit", "admitted", "admits"}, {"announce", "announced"},
            {"explain", "explained", "explains"}, {"witness", "witnessed", "witnesses"},
            {"smell", "smelled", "smelt", "smells"}, {"overhear", "overheard", "overhears"}, {"spot", "spotted", "spots"},
            {"burn", "burned"}, {"fail", "failed", "fails"}, {"refuse", "refused", "refuses"}, {"agree", "agreed", "agrees"},
            {"sigh", "sighed", "sighs"}, {"nod", "nodded", "nods"}, {"blink", "blinked"}, {"kneel", "knelt", "kneels"},
            {"row", "rowed", "rows"}, {"swing", "swung", "swings"}, {"rest", "rested", "rests"},
            {"return", "returned"}, {"assume", "assumed", "assumes"}, {"reckon", "reckoned", "reckons"},
            {"quit", "quits"}, {"recollect", "recollected"}, {"remind", "reminded", "reminds"},
        };
        for (String[] row : irregular) {
            for (String form : row) {
                m.putIfAbsent(form, row[0]);
            }
        }
        return Map.copyOf(m);
    }

    /** Lemma of a form, or null when the form is not a known verb. */
    public static String lemma(String key) {
        return LEMMA.get(key);
    }
}
