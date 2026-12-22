package org.dynamisengine.literarynlp.bench;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;
import org.dynamisengine.literarynlp.source.Book;
import org.dynamisengine.literarynlp.source.Chapter;
import org.dynamisengine.literarynlp.source.Paragraph;

/**
 * A deterministic synthetic novel for benchmarks: the same seed and length always give the same
 * text. It mixes narration, dialogue with and without speech tags, honorifics, shared surnames,
 * dates, relative times, travel between places and kinship descriptions, so every pipeline stage has
 * work to do. It is not meant to read well and is never used for accuracy.
 */
public final class SyntheticNovel {
    private static final String[][] PEOPLE = {
        {"Mara", "Quill", "she"}, {"Edith", "Hale", "she"}, {"Tomas", "Hale", "he"}, {"Arthur", "Hale", "he"},
        {"Kenji", "Mori", "he"}, {"Zoë", "Brandt", "she"}, {"Ines", "Varga", "she"}, {"Oskar", "Lind", "he"},
        {"Greta", "Lind", "she"}, {"Abel", "Stone", "he"}, {"Renée", "Duval", "she"}, {"Rui", "Okada", "he"},
    };
    private static final String[] PLACES = {"Harrowgate", "Ostwick", "Calder", "Port Senna", "Mount Ashby", "Dunmore"};
    private static final String[] MONTHS = {"January", "February", "March", "April", "May", "June", "July", "August",
        "September", "October", "November", "December"};
    private static final String[] VERBS = {"walked to", "looked at", "waited near", "spoke with", "remembered",
        "heard about", "wrote to", "followed", "left", "reached"};
    private static final String[] OBJECTS = {"the mill", "the ferry landing", "the inn", "the old road", "the river",
        "the ledger", "the stable", "the market", "the bridge", "the chapel"};
    private static final String[] SAYINGS = {"I will meet you at the mill", "Nobody crosses after dark",
        "The river keeps what it takes", "Mind the third plank", "Did you hear the bell?", "Not tonight",
        "We should have left yesterday", "Tell no one what you saw", "The letter came too late",
        "I only meant—", "Where is he?", "Come here!"};
    private static final String[] TAGS = {"said", "asked", "whispered", "replied", "called"};
    private static final String[] KIN = {"brother", "sister", "father", "mother", "cousin", "friend"};

    private SyntheticNovel() {
    }

    /** Generates a book of at least {@code words} words in {@code chapters} chapters. */
    public static Book generate(long seed, int words, int chapters) {
        SplittableRandom r = new SplittableRandom(seed);
        int perChapter = Math.max(1, words / chapters);
        List<Chapter> out = new ArrayList<>();
        int year = 1860;
        for (int c = 1; c <= chapters; c++) {
            List<Paragraph> ps = new ArrayList<>();
            int count = 0;
            int p = 0;
            year += r.nextInt(2);
            while (count < perChapter) {
                String text = paragraph(r, year);
                ps.add(new Paragraph("ch" + c + ".p" + ++p, text));
                count += text.split("\\s+").length;
            }
            out.add(new Chapter("ch" + c, "Chapter " + c, ps));
        }
        return new Book("synthetic-" + seed, "Synthetic novel " + seed, out);
    }

    /** Number of whitespace-separated words in a book. */
    public static int wordCount(Book book) {
        int n = 0;
        for (Paragraph p : book.paragraphs()) {
            if (!p.text().isBlank()) {
                n += p.text().trim().split("\\s+").length;
            }
        }
        return n;
    }

    private static String paragraph(SplittableRandom r, int year) {
        String[] a = PEOPLE[r.nextInt(PEOPLE.length)];
        String[] b = PEOPLE[r.nextInt(PEOPLE.length)];
        StringBuilder sb = new StringBuilder();
        switch (r.nextInt(6)) {
            case 0 -> {
                sb.append("“").append(SAYINGS[r.nextInt(SAYINGS.length)]).append(",” ").append(a[0]).append(' ')
                        .append(TAGS[r.nextInt(TAGS.length)]).append(". ");
                sb.append(cap(a[2])).append(' ').append(VERBS[r.nextInt(VERBS.length)]).append(' ')
                        .append(OBJECTS[r.nextInt(OBJECTS.length)]).append('.');
            }
            case 1 -> {
                sb.append("“").append(SAYINGS[r.nextInt(SAYINGS.length)]).append("”");
                if (r.nextBoolean()) {
                    sb.append(" ").append(honorific(a)).append(' ').append(a[1]).append(" did not answer.");
                }
            }
            case 2 -> {
                int day = 1 + r.nextInt(27);
                String month = MONTHS[r.nextInt(12)];
                sb.append(a[0]).append(' ').append(a[1]).append(" left ").append(PLACES[r.nextInt(PLACES.length)])
                        .append(" on ").append(day).append(' ').append(month);
                if (r.nextBoolean()) {
                    sb.append(' ').append(year);
                }
                sb.append(" and reached ").append(PLACES[r.nextInt(PLACES.length)]).append(" on ")
                        .append(Math.min(28, day + r.nextInt(5))).append(' ').append(month).append('.');
                sb.append(" Some days later ").append(a[0]).append(" was back in ").append(PLACES[r.nextInt(PLACES.length)])
                        .append(", though the roads were mud to the axles.");
            }
            case 3 -> {
                sb.append(a[0]).append(' ').append(VERBS[r.nextInt(VERBS.length)]).append(' ').append(b[0]).append(' ')
                        .append(b[1]).append(", and ").append(a[2]).append(" did not look back. ");
                sb.append(cap(possessive(a[2]))).append(' ').append(KIN[r.nextInt(KIN.length)])
                        .append(" had warned ").append(objectPronoun(a[2])).append(" about ")
                        .append(OBJECTS[r.nextInt(OBJECTS.length)]).append('.');
            }
            case 4 -> {
                sb.append("The wind came off the river all evening. ").append(a[0]).append(" heard nothing of it; ")
                        .append(a[2]).append(" was asleep. ").append(b[0]).append(" might have seen the stranger, or ")
                        .append(b[2]).append(" might not.");
            }
            default -> {
                sb.append("In ").append(MONTHS[r.nextInt(12)]).append(' ').append(year).append(", snow lay over ")
                        .append(PLACES[r.nextInt(PLACES.length)]).append(". ").append(a[0]).append(' ').append(a[1])
                        .append(" was born in ").append(year - 20 - r.nextInt(50)).append(". At ").append(20 + r.nextInt(50))
                        .append(' ').append(a[2]).append(" still climbed to the landing every morning.");
            }
        }
        if (r.nextInt(4) == 0) {
            sb.append(" “").append(SAYINGS[r.nextInt(SAYINGS.length)]).append(",” ").append(b[0]).append(' ')
                    .append(TAGS[r.nextInt(TAGS.length)]).append(" to ").append(a[0]).append('.');
        }
        return sb.toString();
    }

    private static String honorific(String[] p) {
        return p[2].equals("he") ? "Mr." : "Mrs.";
    }

    private static String possessive(String pronoun) {
        return pronoun.equals("he") ? "his" : "her";
    }

    private static String objectPronoun(String pronoun) {
        return pronoun.equals("he") ? "him" : "her";
    }

    private static String cap(String s) {
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
