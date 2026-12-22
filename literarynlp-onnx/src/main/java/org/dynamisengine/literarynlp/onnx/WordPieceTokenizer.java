package org.dynamisengine.literarynlp.onnx;

import java.io.IOException;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalInt;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.source.BookJson;

/**
 * A BERT WordPiece tokenizer that reproduces Hugging Face {@code tokenizers} exactly for the
 * configuration a {@code tokenizer.json} declares: {@code BertNormalizer} (clean text, Chinese
 * characters, accent stripping, lowercasing), {@code BertPreTokenizer}, a {@code WordPiece} model and a
 * {@code [CLS] … [SEP]} post-processor, with right truncation.
 *
 * <p>Every subword keeps the UTF-16 span of the original text it came from, so a model input can be
 * traced back to document offsets (see {@link Encoding#citeSubword}). The pipeline, in the
 * reference's order:
 * <ol>
 *   <li>special-token strings written in the text ({@code [MASK]}, {@code [CLS]}, …) are matched
 *       case-sensitively on the original text, leftmost-longest, and become single subwords;</li>
 *   <li>clean text removes controls, format characters, private-use characters, NUL and U+FFFD and
 *       turns whitespace into spaces; Chinese characters are surrounded by spaces;</li>
 *   <li>accent stripping decomposes each character (NFD) and drops non-spacing marks; lowercasing is
 *       per character (a final capital sigma becomes σ, not ς);</li>
 *   <li>the text is split on whitespace and around each punctuation character;</li>
 *   <li>each word becomes the greedy longest-match WordPiece subwords, or one {@code [UNK]} when it
 *       is longer than the character limit or any part is missing from the vocabulary;</li>
 *   <li>subwords beyond {@code maxLength - 2} are dropped and {@code [CLS]}/{@code [SEP]} added.</li>
 * </ol>
 *
 * <p>Character classes come from a table captured from the reference (see {@code CharClasses}), so
 * results do not depend on the JDK's Unicode version for those decisions. Decomposition and case
 * mapping use the JDK ({@link Normalizer}, {@link Character#toLowerCase(int)}); an exhaustive
 * single-code-point comparison in the tests guards that. Known theoretical divergence: canonical
 * reordering of combining marks is applied per source character, not across characters, which can
 * only matter for two or more stacked marks that survive accent stripping. A lone surrogate, which
 * the reference cannot receive, is removed like a control character.
 *
 * <p>Instances are immutable and thread-safe.
 */
public final class WordPieceTokenizer {
    private static final int NFD_FREE_BELOW = 0xC0;

    private final Map<String, Integer> vocab;
    private final String[] pieces;
    private final List<AddedToken> addedTokens;
    private final String addedTokenStarts;
    private final String unkToken;
    private final String clsToken;
    private final String sepToken;
    private final int unkId;
    private final int clsId;
    private final int sepId;
    private final int padId;
    private final String prefix;
    private final int maxInputCharsPerWord;
    private final int maxPieceCodePoints;
    private final int maxLength;
    private final boolean cleanText;
    private final boolean handleChineseChars;
    private final boolean stripAccents;
    private final boolean lowercase;
    private final CharClasses classes = CharClasses.get();

    private record AddedToken(String content, int id) {
    }

    private WordPieceTokenizer(Map<String, Integer> vocab, List<AddedToken> addedTokens, String unkToken,
                               String clsToken, String sepToken, int padId, String prefix,
                               int maxInputCharsPerWord, int maxLength, boolean cleanText,
                               boolean handleChineseChars, boolean stripAccents, boolean lowercase) {
        if (maxLength < 2) {
            throw new IllegalArgumentException("maxLength must leave room for [CLS] and [SEP]: " + maxLength);
        }
        this.vocab = Map.copyOf(vocab);
        int size = 0;
        for (int id : vocab.values()) {
            size = Math.max(size, id + 1);
        }
        this.pieces = new String[size];
        int longest = 1;
        for (Map.Entry<String, Integer> e : vocab.entrySet()) {
            if (pieces[e.getValue()] != null) {
                throw new IllegalArgumentException("vocabulary id " + e.getValue() + " used twice");
            }
            pieces[e.getValue()] = e.getKey();
            longest = Math.max(longest, e.getKey().codePointCount(0, e.getKey().length()));
        }
        this.maxPieceCodePoints = longest;
        List<AddedToken> added = new ArrayList<>(addedTokens);
        added.sort(Comparator.comparingInt((AddedToken t) -> t.content().length()).reversed());
        this.addedTokens = List.copyOf(added);
        StringBuilder starts = new StringBuilder();
        for (AddedToken t : added) {
            if (starts.indexOf(t.content().substring(0, 1)) < 0) {
                starts.append(t.content().charAt(0));
            }
        }
        this.addedTokenStarts = starts.toString();
        this.unkToken = unkToken;
        this.clsToken = clsToken;
        this.sepToken = sepToken;
        this.unkId = requireId(unkToken);
        this.clsId = requireId(clsToken);
        this.sepId = requireId(sepToken);
        this.padId = padId;
        this.prefix = prefix;
        this.maxInputCharsPerWord = maxInputCharsPerWord;
        this.maxLength = maxLength;
        this.cleanText = cleanText;
        this.handleChineseChars = handleChineseChars;
        this.stripAccents = stripAccents;
        this.lowercase = lowercase;
    }

    /**
     * Reads a Hugging Face {@code tokenizer.json}. Only the BERT WordPiece configuration is accepted;
     * anything else (another normaliser, pre-tokenizer, model or post-processor, normalised or
     * word-bounded added tokens, left truncation, a stride) is rejected rather than approximated.
     *
     * @param tokenizerJson path to {@code tokenizer.json}
     * @return the tokenizer, truncating to the file's {@code truncation.max_length} (512 when absent)
     * @throws IOException if the file cannot be read or declares an unsupported configuration
     */
    public static WordPieceTokenizer fromTokenizerJson(Path tokenizerJson) throws IOException {
        Map<String, Object> root;
        try {
            root = Json.parseObject(BookJson.readStrictUtf8(tokenizerJson));
        } catch (Json.JsonException e) {
            throw new IOException(tokenizerJson.getFileName() + ": " + e.getMessage(), e);
        }
        try {
            return fromJson(root);
        } catch (Json.JsonException | IllegalArgumentException e) {
            throw new IOException(tokenizerJson.getFileName() + ": " + e.getMessage(), e);
        }
    }

    /**
     * Reads a BERT {@code vocab.txt} (one entry per line, the line number is the id) with the
     * uncased BERT defaults: every normaliser step on, {@code ##} continuation, 100 characters per
     * word, {@code [PAD] [UNK] [CLS] [SEP] [MASK]} matched in text when present in the vocabulary.
     *
     * @param vocabTxt  path to {@code vocab.txt}
     * @param maxLength maximum subwords including {@code [CLS]} and {@code [SEP]}
     * @return the tokenizer
     * @throws IOException if the file cannot be read
     */
    public static WordPieceTokenizer fromVocabTxt(Path vocabTxt, int maxLength) throws IOException {
        String text = BookJson.readStrictUtf8(vocabTxt);
        Map<String, Integer> vocab = new HashMap<>();
        String[] lines = text.split("\n", -1);
        int count = text.endsWith("\n") ? lines.length - 1 : lines.length;
        for (int i = 0; i < count; i++) {
            String piece = lines[i].stripTrailing();
            if (vocab.putIfAbsent(piece, i) != null) {
                throw new IOException(vocabTxt.getFileName() + ": duplicate entry " + piece + " on line " + (i + 1));
            }
        }
        List<AddedToken> added = new ArrayList<>();
        for (String special : List.of("[PAD]", "[UNK]", "[CLS]", "[SEP]", "[MASK]")) {
            Integer id = vocab.get(special);
            if (id != null) {
                added.add(new AddedToken(special, id));
            }
        }
        return new WordPieceTokenizer(vocab, added, "[UNK]", "[CLS]", "[SEP]", vocab.getOrDefault("[PAD]", 0),
                "##", 100, maxLength, true, true, true, true);
    }

    /** The same tokenizer truncating to another maximum length (special tokens included). */
    public WordPieceTokenizer withMaxLength(int newMaxLength) {
        List<AddedToken> added = new ArrayList<>(addedTokens);
        return new WordPieceTokenizer(vocab, added, unkToken, clsToken, sepToken, padId, prefix,
                maxInputCharsPerWord, newMaxLength, cleanText, handleChineseChars, stripAccents, lowercase);
    }

    /** Maximum subwords per encoding, {@code [CLS]} and {@code [SEP]} included. */
    public int maxLength() {
        return maxLength;
    }

    /** Number of vocabulary ids. */
    public int vocabularySize() {
        return pieces.length;
    }

    /** Id of a vocabulary entry. */
    public OptionalInt id(String piece) {
        Integer id = vocab.get(piece);
        return id == null ? OptionalInt.empty() : OptionalInt.of(id);
    }

    /** Vocabulary entry for an id. */
    public String piece(int id) {
        return pieces[id];
    }

    /** Padding id used when batching. */
    public int padId() {
        return padId;
    }

    /** Id of {@code [UNK]}. */
    public int unkId() {
        return unkId;
    }

    /**
     * Encodes one string: {@code [CLS]}, its subwords (truncated to {@code maxLength - 2}), {@code [SEP]}.
     *
     * @param text exact text; any string, empty included
     * @return the encoding with source spans
     */
    public Encoding encode(String text) {
        Objects.requireNonNull(text, "text");
        List<Subword> content = new ArrayList<>();
        int[] word = {0};
        int segmentStart = 0;
        int i = 0;
        while (i < text.length()) {
            AddedToken match = addedTokenAt(text, i);
            if (match == null) {
                i++;
                continue;
            }
            encodeSegment(text, segmentStart, i, content, word);
            content.add(new Subword(match.id(), match.content(), i, i + match.content().length(), word[0]++, false));
            i += match.content().length();
            segmentStart = i;
        }
        encodeSegment(text, segmentStart, text.length(), content, word);
        int keep = Math.min(content.size(), maxLength - 2);
        List<Subword> all = new ArrayList<>(keep + 2);
        all.add(Subword.special(clsId, clsToken));
        all.addAll(content.subList(0, keep));
        all.add(Subword.special(sepId, sepToken));
        return new Encoding(text, all, content.size() + 2);
    }

    // ------------------------------------------------------------------ pipeline

    private AddedToken addedTokenAt(String text, int i) {
        if (addedTokenStarts.indexOf(text.charAt(i)) < 0) {
            return null;
        }
        for (AddedToken t : addedTokens) {
            if (text.startsWith(t.content(), i)) {
                return t;
            }
        }
        return null;
    }

    private void encodeSegment(String text, int from, int to, List<Subword> out, int[] word) {
        if (from >= to) {
            return;
        }
        Chars norm = normalize(text, from, to);
        int i = 0;
        while (i < norm.size) {
            int c = norm.cp[i];
            if (CharClasses.isWhitespace(c)) {
                i++;
            } else if (classes.of(c) == CharClasses.PUNCTUATION) {
                wordPiece(norm, i, i + 1, out, word[0]++);
                i++;
            } else {
                int j = i + 1;
                while (j < norm.size && !CharClasses.isWhitespace(norm.cp[j])
                        && classes.of(norm.cp[j]) != CharClasses.PUNCTUATION) {
                    j++;
                }
                wordPiece(norm, i, j, out, word[0]++);
                i = j;
            }
        }
    }

    private Chars normalize(String text, int from, int to) {
        Chars cleaned = new Chars(to - from + 8);
        int p = from;
        while (p < to) {
            int cp = text.codePointAt(p);
            int start = p;
            p += Character.charCount(cp);
            if (cleanText) {
                if (cp >= 0xD800 && cp <= 0xDFFF) {
                    continue;
                }
                if (classes.of(cp) == CharClasses.CONTROL) {
                    continue;
                }
                if (CharClasses.isWhitespace(cp)) {
                    cp = ' ';
                }
            }
            if (handleChineseChars && CharClasses.isChinese(cp)) {
                cleaned.add(' ', start, p);
                cleaned.add(cp, start, p);
                cleaned.add(' ', start, p);
            } else {
                cleaned.add(cp, start, p);
            }
        }
        if (!stripAccents && !lowercase) {
            return cleaned;
        }
        Chars out = new Chars(cleaned.size + 8);
        for (int k = 0; k < cleaned.size; k++) {
            int cp = cleaned.cp[k];
            int start = cleaned.start[k];
            int end = cleaned.end[k];
            if (stripAccents && cp >= NFD_FREE_BELOW) {
                String decomposed = Normalizer.normalize(Character.toString(cp), Normalizer.Form.NFD);
                int q = 0;
                while (q < decomposed.length()) {
                    int d = decomposed.codePointAt(q);
                    q += Character.charCount(d);
                    if (classes.of(d) != CharClasses.MARK) {
                        addLowered(out, d, start, end);
                    }
                }
            } else {
                addLowered(out, cp, start, end);
            }
        }
        return out;
    }

    private void addLowered(Chars out, int cp, int start, int end) {
        if (!lowercase) {
            out.add(cp, start, end);
        } else if (cp < 0x80) {
            out.add(cp >= 'A' && cp <= 'Z' ? cp + 32 : cp, start, end);
        } else if (cp == 0x130) {
            // The only unconditional multi-character lowercase mapping (SpecialCasing.txt).
            out.add('i', start, end);
            out.add(0x307, start, end);
        } else {
            out.add(Character.toLowerCase(cp), start, end);
        }
    }

    private void wordPiece(Chars norm, int from, int to, List<Subword> out, int word) {
        int n = to - from;
        if (n > maxInputCharsPerWord) {
            out.add(new Subword(unkId, unkToken, norm.start[from], norm.end[to - 1], word, false));
            return;
        }
        StringBuilder sb = new StringBuilder(n + 4);
        int[] offset = new int[n + 1];
        for (int k = 0; k < n; k++) {
            offset[k] = sb.length();
            sb.appendCodePoint(norm.cp[from + k]);
        }
        offset[n] = sb.length();
        String w = sb.toString();
        int mark = out.size();
        int start = 0;
        while (start < n) {
            int end = Math.min(n, start + maxPieceCodePoints);
            String found = null;
            Integer id = null;
            while (start < end) {
                String sub = w.substring(offset[start], offset[end]);
                if (start > 0) {
                    sub = prefix + sub;
                }
                id = vocab.get(sub);
                if (id != null) {
                    found = sub;
                    break;
                }
                end--;
            }
            if (found == null) {
                out.subList(mark, out.size()).clear();
                out.add(new Subword(unkId, unkToken, norm.start[from], norm.end[to - 1], word, false));
                return;
            }
            out.add(new Subword(id, found, norm.start[from + start], norm.end[from + end - 1], word, false));
            start = end;
        }
    }

    private int requireId(String token) {
        Integer id = vocab.get(token);
        if (id == null) {
            throw new IllegalArgumentException("vocabulary has no " + token);
        }
        return id;
    }

    /** Normalised code points with the UTF-16 span of the source character each came from. */
    private static final class Chars {
        int[] cp;
        int[] start;
        int[] end;
        int size;

        Chars(int capacity) {
            cp = new int[capacity];
            start = new int[capacity];
            end = new int[capacity];
        }

        void add(int c, int s, int e) {
            if (size == cp.length) {
                int n = size * 2 + 8;
                cp = Arrays.copyOf(cp, n);
                start = Arrays.copyOf(start, n);
                end = Arrays.copyOf(end, n);
            }
            cp[size] = c;
            start[size] = s;
            end[size] = e;
            size++;
        }
    }

    // ------------------------------------------------------------------ tokenizer.json

    private static WordPieceTokenizer fromJson(Map<String, Object> root) {
        Map<String, Object> normalizer = Json.object(root, "normalizer");
        expectType(normalizer, "normalizer", "BertNormalizer");
        boolean lowercase = Json.bool(normalizer, "lowercase", true);
        boolean stripAccents = Json.bool(normalizer, "strip_accents", lowercase);
        boolean cleanText = Json.bool(normalizer, "clean_text", true);
        boolean chinese = Json.bool(normalizer, "handle_chinese_chars", true);

        expectType(Json.object(root, "pre_tokenizer"), "pre_tokenizer", "BertPreTokenizer");

        Map<String, Object> model = Json.object(root, "model");
        expectType(model, "model", "WordPiece");
        String unk = Json.str(model, "unk_token");
        String prefix = Json.str(model, "continuing_subword_prefix", "##");
        int maxChars = Json.integer(model, "max_input_chars_per_word", 100);
        Map<String, Integer> vocab = new HashMap<>();
        for (Map.Entry<String, Object> e : Json.object(model, "vocab").entrySet()) {
            if (!(e.getValue() instanceof Long id) || id < 0 || id > Integer.MAX_VALUE) {
                throw new IllegalArgumentException("bad vocabulary id for " + e.getKey());
            }
            vocab.put(e.getKey(), id.intValue());
        }

        String[] clsSep = specialTokens(Json.object(root, "post_processor"));

        int maxLength = 512;
        Object truncationValue = root.get("truncation");
        if (truncationValue != null) {
            Map<String, Object> truncation = Json.asObject(truncationValue);
            maxLength = Json.integer(truncation, "max_length");
            if (!"Right".equals(Json.str(truncation, "direction", "Right"))) {
                throw new IllegalArgumentException("only right truncation is supported");
            }
            if (Json.integer(truncation, "stride", 0) != 0) {
                throw new IllegalArgumentException("a truncation stride is not supported");
            }
        }

        List<AddedToken> added = new ArrayList<>();
        for (Map<String, Object> t : Json.objects(root, "added_tokens")) {
            String content = Json.str(t, "content");
            if (Json.bool(t, "normalized", false) || Json.bool(t, "single_word", false)
                    || Json.bool(t, "lstrip", false) || Json.bool(t, "rstrip", false)) {
                throw new IllegalArgumentException("added token " + content
                        + " uses normalized, single_word, lstrip or rstrip matching, which is not supported");
            }
            if (content.isEmpty()) {
                throw new IllegalArgumentException("empty added token");
            }
            int id = Json.integer(t, "id");
            Integer inVocab = vocab.get(content);
            if (inVocab == null) {
                vocab.put(content, id);
            } else if (inVocab != id) {
                throw new IllegalArgumentException("added token " + content + " has id " + id + " but the vocabulary says " + inVocab);
            }
            added.add(new AddedToken(content, id));
        }

        int padId = vocab.getOrDefault("[PAD]", 0);
        Object paddingValue = root.get("padding");
        if (paddingValue != null) {
            padId = Json.integer(Json.asObject(paddingValue), "pad_id", padId);
        }
        return new WordPieceTokenizer(vocab, added, unk, clsSep[0], clsSep[1], padId, prefix, maxChars, maxLength,
                cleanText, chinese, stripAccents, lowercase);
    }

    private static void expectType(Map<String, Object> component, String name, String type) {
        String actual = Json.str(component, "type", null);
        if (!type.equals(actual)) {
            throw new IllegalArgumentException(name + " is " + actual + "; only " + type + " is supported");
        }
    }

    /** Reads {@code [CLS]} and {@code [SEP]} from a TemplateProcessing or BertProcessing post-processor. */
    private static String[] specialTokens(Map<String, Object> post) {
        String type = Json.str(post, "type", null);
        if ("BertProcessing".equals(type)) {
            return new String[] {pairName(post, "cls"), pairName(post, "sep")};
        }
        if (!"TemplateProcessing".equals(type)) {
            throw new IllegalArgumentException("post_processor is " + type
                    + "; only TemplateProcessing [CLS] $A [SEP] and BertProcessing are supported");
        }
        List<Map<String, Object>> single = Json.objects(post, "single");
        if (single.size() != 3) {
            throw new IllegalArgumentException("expected a [CLS] $A [SEP] template");
        }
        String cls = templateSpecial(single.get(0));
        Map<String, Object> sequence = Json.object(single.get(1), "Sequence");
        if (!"A".equals(Json.str(sequence, "id", null)) || Json.integer(sequence, "type_id", 0) != 0) {
            throw new IllegalArgumentException("expected the template's middle item to be sequence A with type 0");
        }
        String sep = templateSpecial(single.get(2));
        Map<String, Object> specials = Json.object(post, "special_tokens");
        for (String token : List.of(cls, sep)) {
            List<String> tokens = Json.strings(Json.object(specials, token), "tokens");
            if (!tokens.equals(List.of(token))) {
                throw new IllegalArgumentException("special token " + token + " must map to itself alone");
            }
        }
        return new String[] {cls, sep};
    }

    private static String templateSpecial(Map<String, Object> item) {
        Map<String, Object> special = Json.object(item, "SpecialToken");
        if (special.isEmpty() || Json.integer(special, "type_id", 0) != 0) {
            throw new IllegalArgumentException("expected a special token of type 0 in the template");
        }
        return Json.str(special, "id");
    }

    private static String pairName(Map<String, Object> post, String key) {
        Object v = post.get(key);
        if (!(v instanceof List<?> list) || list.isEmpty() || !(list.getFirst() instanceof String s)) {
            throw new IllegalArgumentException("BertProcessing " + key + " must be [token, id]");
        }
        return s;
    }
}
