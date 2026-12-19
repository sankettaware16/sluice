package dev.sluice.core.proxy;

import static org.junit.jupiter.api.Assertions.*;

import dev.sluice.core.msg.*;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import org.junit.jupiter.api.Test;

class ProxyRulesTest {
    private static HttpRequest req(String body) {
        return new HttpRequest("POST", "/", Protocol.HTTP_1_1,
            HttpHeaders.EMPTY.add("Host", "h").add("User-Agent", "curl/8"), body.getBytes(StandardCharsets.ISO_8859_1), false);
    }

    @Test void scopeTable() {
        PatternScope s = new PatternScope(
            List.of(new PatternScope.Rule("https", Pattern.compile(".*\\.example\\.test"), 0, "/")),
            List.of(new PatternScope.Rule(null, null, 0, "/admin")));
        Object[][] cases = {
            {"https", "a.example.test", 443, "/x", true},
            {"http", "a.example.test", 80, "/x", false},
            {"https", "a.example.test", 443, "/admin/x", false},
            {"https", "other.test", 443, "/x", false},
        };
        for (Object[] c : cases)
            assertEquals(c[4], s.inScope((String) c[0], (String) c[1], (Integer) c[2], (String) c[3]), java.util.Arrays.toString(c));
        assertFalse(new PatternScope(List.of(), List.of()).inScope("http", "h", 80, "/"));
    }

    @Test void headerRuleReplacesAndRemoves() {
        HttpRequest r = new MatchReplace(List.of(
            MatchReplace.Rule.regex(MatchReplace.Target.REQUEST_HEADER, "^User-Agent: .*$", "User-Agent: sluice"),
            MatchReplace.Rule.literal(MatchReplace.Target.REQUEST_HEADER, "Host: h", "")))
            .rewriteRequest(req(""));
        assertEquals("sluice", r.headers().first("User-Agent").orElseThrow());
        assertTrue(r.headers().first("Host").isEmpty());
    }

    @Test void bodyRuleKeepsBytesAndOnlyAppliesToItsDirection() {
        HttpRequest in = req("abcÿ");
        MatchReplace m = new MatchReplace(List.of(
            MatchReplace.Rule.literal(MatchReplace.Target.REQUEST_BODY, "b", "BB"),
            MatchReplace.Rule.literal(MatchReplace.Target.RESPONSE_BODY, "a", "X")));
        HttpRequest out = m.rewriteRequest(in);
        assertArrayEquals("aBBcÿ".getBytes(StandardCharsets.ISO_8859_1), out.body());
        assertSame(in, new MatchReplace(List.of()).rewriteRequest(in));
        HttpResponse resp = new HttpResponse(200, "OK", Protocol.HTTP_1_1, HttpHeaders.EMPTY, "aaa".getBytes(), false);
        assertArrayEquals("XXX".getBytes(), m.rewriteResponse(resp).body());
    }

    @Test void disabledAndInvalidRules() {
        MatchReplace.Rule off = new MatchReplace.Rule(false, MatchReplace.Target.REQUEST_BODY, Pattern.compile("a"), "z");
        HttpRequest in = req("a");
        assertSame(in, new MatchReplace(List.of(off)).rewriteRequest(in));
        assertThrows(PatternSyntaxException.class, () -> MatchReplace.Rule.regex(MatchReplace.Target.REQUEST_BODY, "(", "x"));
    }

    @Test void interceptForwardEditDropAndOff() throws Exception {
        InterceptQueue q = new InterceptQueue();
        assertInstanceOf(InterceptGate.Forward.class, q.request(req("")).get());
        q.setEnabled(true);
        var f = q.request(req("x"));
        assertFalse(f.isDone());
        assertEquals(1, q.pendingRequests().size());
        q.pendingRequests().get(0).forward(req("edited"));
        assertEquals("edited", new String(((InterceptGate.Forward<HttpRequest>) f.get()).message().body()));
        assertTrue(q.pendingRequests().isEmpty());
        var g = q.request(req("y"));
        assertTrue(q.pendingRequests().get(0).drop());
        assertInstanceOf(InterceptGate.Drop.class, g.get());
        var h = q.request(req("z"));
        q.releaseAllForwarding();
        assertInstanceOf(InterceptGate.Forward.class, h.get());
        q.setRequestRule(r -> false);
        assertTrue(q.request(req("n")).isDone());
    }
}
