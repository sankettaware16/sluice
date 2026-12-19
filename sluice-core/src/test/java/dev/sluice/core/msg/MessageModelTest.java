package dev.sluice.core.msg;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

class MessageModelTest {
    private static HttpRequest req(byte[] body) {
        return new HttpRequest("POST", "/p", Protocol.HTTP_1_1,
            HttpHeaders.EMPTY.add("Host", "example.test").add("Content-Length", "99"), body, false);
    }

    @Test void headersKeepOrderCaseAndDuplicates() {
        HttpHeaders h = HttpHeaders.EMPTY.add("X-A", "1").add("x-a", "2").add("Host", "h");
        assertEquals("1", h.first("X-A").orElseThrow());
        assertEquals(List.of("1", "2"), h.all("x-A"));
        assertEquals("x-a", h.entries().get(1).name());
    }

    @Test void setReplacesInPlaceAndDropsDuplicates() {
        HttpHeaders h = HttpHeaders.EMPTY.add("A", "1").add("B", "2").add("a", "3").set("A", "9");
        assertEquals(List.of("A", "B"), h.entries().stream().map(HttpHeaders.Header::name).toList());
        assertEquals("9", h.first("a").orElseThrow());
    }

    @Test void requestSerialisesWithoutNormalising() {
        String s = new String(req("ab".getBytes(StandardCharsets.UTF_8)).toHttp1Bytes(), StandardCharsets.ISO_8859_1);
        assertEquals("POST /p HTTP/1.1\r\nHost: example.test\r\nContent-Length: 99\r\n\r\nab", s);
    }

    @Test void responseSerialises() {
        HttpResponse r = new HttpResponse(404, "Not Found", Protocol.HTTP_1_1, HttpHeaders.EMPTY.add("A", "b"), new byte[]{'x'}, false);
        assertEquals("HTTP/1.1 404 Not Found\r\nA: b\r\n\r\nx", new String(r.toHttp1Bytes(), StandardCharsets.ISO_8859_1));
    }

    @Test void structuralEqualityAndHash() {
        HttpRequest a = req(new byte[]{1, 2}), b = req(new byte[]{1, 2}), c = req(new byte[]{1, 3});
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
        assertNotEquals(a, c);
        WebSocketFrame f1 = new WebSocketFrame(WebSocketFrame.Direction.CLIENT_TO_SERVER, WebSocketFrame.Opcode.TEXT, true, new byte[]{1});
        WebSocketFrame f2 = new WebSocketFrame(WebSocketFrame.Direction.CLIENT_TO_SERVER, WebSocketFrame.Opcode.TEXT, true, new byte[]{1});
        assertEquals(f1, f2);
        assertEquals(f1.hashCode(), f2.hashCode());
    }

    @Test void bodiesCopiedSafeAccessorButUnsafeSharesArray() {
        byte[] b = {1, 2};
        HttpResponse r = new HttpResponse(200, "OK", Protocol.HTTP_1_1, HttpHeaders.EMPTY, b, false);
        b[0] = 9;
        assertEquals(1, r.body()[0]);
        r.body()[1] = 9;
        assertEquals(2, r.body()[1]);
        assertSame(r.bodyUnsafe(), r.bodyUnsafe());
    }

    @Test void withBodyClearsStreaming() {
        HttpRequest r = new HttpRequest("GET", "/", Protocol.HTTP_1_1, HttpHeaders.EMPTY, new byte[0], true);
        assertFalse(r.withBody(new byte[]{1}).streaming());
        assertTrue(r.withHeaders(HttpHeaders.EMPTY.add("A", "1")).streaming());
    }

    @Test void targetOriginAndAbsoluteForm() {
        Target t = Target.parse("/a/b?x=1&y=%20z", "h.test:8080", false);
        assertEquals(new Target("http", "h.test", 8080, "/a/b", "x=1&y=%20z"), t);
        assertEquals(" z", t.queryValue("y").orElseThrow());
        Target u = Target.parse("https://s.test/p?q=1", null, false);
        assertEquals(443, u.port());
        assertEquals("s.test", u.host());
        assertEquals("/p", u.path());
        assertEquals(6, Target.parse("/", "[::1]:6", false).port());
    }

    @Test void parameterExtraction() {
        assertEquals(List.of(new Param(Param.Type.QUERY, "a", "1"), new Param(Param.Type.QUERY, "b", "")),
            Params.query("a=1&b"));
        assertEquals("x y", Params.form("k=x+y").get(0).value());
        HttpHeaders h = HttpHeaders.EMPTY.add("Cookie", "a=1; b=2").add("Cookie", "c=3");
        assertEquals(3, Params.cookies(h).size());
        String body = "--B\r\nContent-Disposition: form-data; name=\"f\"\r\n\r\nv1\r\n--B\r\nContent-Disposition: form-data; name=\"g\"\r\n\r\nv2\r\n--B--\r\n";
        List<Param> mp = Params.multipart("multipart/form-data; boundary=B", body.getBytes(StandardCharsets.ISO_8859_1));
        assertEquals(List.of("f", "g"), mp.stream().map(Param::name).toList());
        assertEquals("v2", mp.get(1).value());
    }
}
