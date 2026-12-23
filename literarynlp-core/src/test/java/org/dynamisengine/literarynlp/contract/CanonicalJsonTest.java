package org.dynamisengine.literarynlp.contract;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.dynamisengine.literarynlp.json.Json;
import org.junit.jupiter.api.Test;

/** K1 and K2 against golden vectors produced by an independent Python oracle (Q12, SRC-05). */
class CanonicalJsonTest {

    static Map<String, Object> vectors() throws IOException {
        Path p = Path.of(System.getProperty("literarynlp.fixtures", "../fixtures"), "contracts", "canonical-json.v1.json");
        return Json.parseObject(Files.readString(p, StandardCharsets.UTF_8));
    }

    @Test
    void acceptedVectorsEncodeToTheOraclesBytesAndDigest() throws IOException {
        List<Map<String, Object>> accept = Json.objects(vectors(), "accept");
        assertEquals(9, accept.size());
        for (Map<String, Object> v : accept) {
            byte[] in = Json.str(v, "input").getBytes(StandardCharsets.UTF_8);
            byte[] canon = CanonicalJson.write(CanonicalJson.parse(in));
            assertEquals(Json.str(v, "canonicalHex"), HexFormat.of().formatHex(canon), Json.str(v, "name"));
            assertEquals(Json.str(v, "digest"), TypedDigest.of(DigestDomain.EXPORT, canon).wire(), Json.str(v, "name"));
            assertArrayEquals(canon, CanonicalJson.write(CanonicalJson.parseCanonical(canon)));
        }
    }

    @Test
    void rejectedVectorsFailToParse() throws IOException {
        List<Map<String, Object>> reject = Json.objects(vectors(), "reject");
        assertEquals(17, reject.size());
        for (Map<String, Object> v : reject) {
            byte[] in = HexFormat.of().parseHex(Json.str(v, "inputHex"));
            assertThrows(CanonicalJson.CanonicalJsonException.class, () -> CanonicalJson.parse(in), Json.str(v, "name"));
        }
    }

    @Test
    void validButNonCanonicalBytesAreRefusedWhereCanonicalFormIsRequired() throws IOException {
        for (Map<String, Object> v : Json.objects(vectors(), "notCanonical")) {
            byte[] in = HexFormat.of().parseHex(Json.str(v, "inputHex"));
            CanonicalJson.parse(in);
            assertThrows(CanonicalJson.CanonicalJsonException.class, () -> CanonicalJson.parseCanonical(in),
                    Json.str(v, "name"));
        }
    }

    @Test
    void domainSeparatedDigestsMatchTheOracle() throws IOException {
        List<String> seen = new ArrayList<>();
        for (Map<String, Object> v : Json.objects(vectors(), "domainVectors")) {
            byte[] bytes = HexFormat.of().parseHex(Json.str(v, "bytesHex"));
            TypedDigest d = TypedDigest.of(DigestDomain.fromWire(Json.str(v, "domain")), bytes);
            assertEquals(Json.str(v, "digest"), d.wire());
            assertEquals(d, TypedDigest.parse(d.wire()));
            seen.add(d.hex());
        }
        assertFalse(seen.get(1).equals(seen.get(2)), "same bytes in different domains differ");
    }

    @Test
    void writerRefusesValuesWithoutACanonicalForm() {
        assertThrows(CanonicalJson.CanonicalJsonException.class, () -> CanonicalJson.write("\uD800"));
        assertThrows(CanonicalJson.CanonicalJsonException.class, () -> CanonicalJson.write("a\uDC00"));
        assertThrows(CanonicalJson.CanonicalJsonException.class, () -> CanonicalJson.write(1.5));
        assertThrows(CanonicalJson.CanonicalJsonException.class, () -> CanonicalJson.write(1L << 53));
        assertThrows(CanonicalJson.CanonicalJsonException.class, () -> CanonicalJson.write(Map.of(1, "x")));
        assertThrows(CanonicalJson.CanonicalJsonException.class, () -> CanonicalJson.write(new Object()));
    }

    @Test
    void limitsAreCheckedBeforeAllocationAndOnWrite() {
        CanonicalJson.Limits tiny = new CanonicalJson.Limits(64, 3, 5, 4, 2, 3);
        assertThrows(CanonicalJson.CanonicalJsonException.class,
                () -> CanonicalJson.parse(new byte[65], tiny), "document size is checked first");
        assertThrows(CanonicalJson.CanonicalJsonException.class,
                () -> CanonicalJson.parse("[[[[1]]]]".getBytes(StandardCharsets.UTF_8), tiny));
        assertThrows(CanonicalJson.CanonicalJsonException.class,
                () -> CanonicalJson.parse("[\"abcdef\"]".getBytes(StandardCharsets.UTF_8), tiny));
        assertThrows(CanonicalJson.CanonicalJsonException.class,
                () -> CanonicalJson.parse("{\"abcde\":1}".getBytes(StandardCharsets.UTF_8), tiny));
        assertThrows(CanonicalJson.CanonicalJsonException.class,
                () -> CanonicalJson.parse("{\"a\":1,\"b\":2,\"c\":3}".getBytes(StandardCharsets.UTF_8), tiny));
        assertThrows(CanonicalJson.CanonicalJsonException.class,
                () -> CanonicalJson.parse("[1,2,3,4]".getBytes(StandardCharsets.UTF_8), tiny));
        assertThrows(CanonicalJson.CanonicalJsonException.class, () -> CanonicalJson.write(List.of(1, 2, 3, 4), tiny));
    }

    @Test
    void parsedMapsAreUnmodifiableAndIterateCanonically() {
        Map<String, Object> m = CanonicalJson.parseCanonicalObject("{\"a\":1,\"b\":[true]}".getBytes(StandardCharsets.UTF_8));
        assertEquals(List.of("a", "b"), new ArrayList<>(m.keySet()));
        assertThrows(UnsupportedOperationException.class, () -> m.put("c", 1L));
        Map<String, Object> unsorted = new LinkedHashMap<>();
        unsorted.put("b", 1);
        unsorted.put("a", 2);
        assertEquals("{\"a\":2,\"b\":1}", CanonicalJson.writeString(unsorted));
    }

    @Test
    void malformedUtf8ReportsTheFirstBadByte() {
        CanonicalJson.CanonicalJsonException e = assertThrows(CanonicalJson.CanonicalJsonException.class,
                () -> CanonicalJson.parse(new byte[] {'[', '"', 'a', (byte) 0xC3, 0x28, '"', ']'}));
        assertEquals(3, e.offset());
        assertTrue(e.getMessage().contains("malformed UTF-8"));
    }

    @Test
    void statusesAreStableValuesWithAnEvolutionPolicy() {
        assertEquals(11, Status.KNOWN.size());
        assertTrue(Status.fromWire("NO_MATCH").isKnown());
        Status future = Status.fromWire("RATE_LIMITED");
        assertFalse(future.isKnown(), "an unknown status is preserved, not mapped to success");
        assertEquals(Status.NO_MATCH, Status.OUT_OF_SCOPE.restricted());
        assertThrows(IllegalArgumentException.class, () -> Status.fromWire("no match"));
        Outcome.Refused<String> hidden = new Outcome.Refused<>(Status.OUT_OF_SCOPE, "item withheld-7 is withheld");
        assertEquals(Status.NO_MATCH, hidden.restricted().status());
        assertFalse(hidden.restricted().reason().contains("withheld"));
    }

    @Test
    void unknownCriticalSemanticsAreRefused() {
        Map<String, Object> rec = Map.of("schema", "x.v2", "critical", List.of("retention-hold"), "retention-hold", true);
        Outcome.Refused<Object> r = Critical.check(rec, java.util.Set.of());
        assertEquals(Status.UNSUPPORTED, r.status());
        assertEquals(null, Critical.check(rec, java.util.Set.of("retention-hold")));
        assertEquals(null, Critical.check(Map.of("schema", "x.v2", "note", "optional"), java.util.Set.of()));
    }

    @Test
    void jsonLinesStreamOneCanonicalValuePerLineAndRefuseTornOrBlankLines() throws java.io.IOException {
        List<Object> values = List.of(Map.of("b", 1L, "a", "x\ny"), List.of("\u2028", 2L), "plain", 3L);
        byte[] bytes = CanonicalJson.writeLines(values, CanonicalJson.Limits.DEFAULT);
        String text = new String(bytes, java.nio.charset.StandardCharsets.UTF_8);
        assertEquals("{\"a\":\"x\\ny\",\"b\":1}\n[\"\u2028\",2]\n\"plain\"\n3\n", text,
                "members sorted, the line feed inside a string escaped, U+2028 kept raw");
        java.io.ByteArrayOutputStream streamed = new java.io.ByteArrayOutputStream();
        assertEquals(4L, CanonicalJson.writeLines(values, streamed, CanonicalJson.Limits.DEFAULT));
        assertArrayEquals(bytes, streamed.toByteArray());
        assertEquals(values.size(), CanonicalJson.parseLines(bytes, CanonicalJson.Limits.DEFAULT).size());
        assertEquals("x\ny", ((Map<?, ?>) CanonicalJson.parseLines(bytes, CanonicalJson.Limits.DEFAULT).getFirst()).get("a"));
        byte[] torn = java.util.Arrays.copyOf(bytes, bytes.length - 1);
        assertThrows(CanonicalJson.CanonicalJsonException.class, () -> CanonicalJson.parseLines(torn, CanonicalJson.Limits.DEFAULT));
        byte[] blank = "1\n\n2\n".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        assertThrows(CanonicalJson.CanonicalJsonException.class, () -> CanonicalJson.parseLines(blank, CanonicalJson.Limits.DEFAULT));
        byte[] nonCanonical = "{\"b\":1,\"a\":2}\n".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        assertThrows(CanonicalJson.CanonicalJsonException.class,
                () -> CanonicalJson.parseLines(nonCanonical, CanonicalJson.Limits.DEFAULT));
        CanonicalJson.Limits small = new CanonicalJson.Limits(8, 64, 100, 100, 100, 100);
        assertThrows(CanonicalJson.CanonicalJsonException.class,
                () -> CanonicalJson.writeLines(List.of("a long string value"), small), "limits apply per line");
        assertEquals(2, CanonicalJson.parseLines("[1]\n[2]\n".getBytes(java.nio.charset.StandardCharsets.UTF_8), small).size());
    }

    @Test
    void anUnorderedCollectionIsRefusedBecauseAnArrayNeedsAnOrder() {
        CanonicalJson.CanonicalJsonException e = assertThrows(CanonicalJson.CanonicalJsonException.class,
                () -> CanonicalJson.write(Map.of("kinds", java.util.Set.of("a", "b"))));
        assertTrue(e.getMessage().contains("no defined order"), e.getMessage());
        assertThrows(CanonicalJson.CanonicalJsonException.class, () -> CanonicalJson.write(new java.util.HashSet<>(List.of(1L, 2L))));
        assertEquals("[\"a\",\"b\"]", CanonicalJson.writeString(new java.util.TreeSet<>(java.util.Set.of("b", "a"))));
        assertEquals("[\"b\",\"a\"]", CanonicalJson.writeString(new java.util.LinkedHashSet<>(List.of("b", "a"))));
        assertEquals("[\"x\"]", CanonicalJson.writeString(java.util.Set.of("x")), "one element has one order");
    }
}
