package dev.sluice.core.proxy;

import dev.sluice.core.msg.HttpHeaders;
import dev.sluice.core.msg.HttpRequest;
import dev.sluice.core.msg.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Ordered match-and-replace rules for headers and bodies, applied once per direction. */
public final class MatchReplace implements Rewriter {
    public enum Target { REQUEST_HEADER, REQUEST_BODY, RESPONSE_HEADER, RESPONSE_BODY }

    /** Throws PatternSyntaxException at construction for an invalid regex. */
    public record Rule(boolean enabled, Target target, Pattern pattern, String replacement) {
        public static Rule literal(Target t, String match, String replacement) {
            return new Rule(true, t, Pattern.compile(Pattern.quote(match)), Matcher.quoteReplacement(replacement));
        }
        public static Rule regex(Target t, String regex, String replacement) {
            return new Rule(true, t, Pattern.compile(regex), replacement);
        }
    }

    private final List<Rule> rules;

    public MatchReplace(List<Rule> rules) { this.rules = List.copyOf(rules); }

    @Override public HttpRequest rewriteRequest(HttpRequest r) {
        HttpHeaders h = r.headers();
        byte[] body = r.bodyUnsafe();
        for (Rule rule : rules) {
            if (!rule.enabled()) continue;
            if (rule.target() == Target.REQUEST_HEADER) h = headers(h, rule);
            else if (rule.target() == Target.REQUEST_BODY) body = body(body, rule);
        }
        if (h == r.headers() && body == r.bodyUnsafe()) return r;
        HttpRequest out = r.withHeaders(h);
        return body == r.bodyUnsafe() ? out : out.withBody(body);
    }

    @Override public HttpResponse rewriteResponse(HttpResponse r) {
        HttpHeaders h = r.headers();
        byte[] body = r.bodyUnsafe();
        for (Rule rule : rules) {
            if (!rule.enabled()) continue;
            if (rule.target() == Target.RESPONSE_HEADER) h = headers(h, rule);
            else if (rule.target() == Target.RESPONSE_BODY) body = body(body, rule);
        }
        if (h == r.headers() && body == r.bodyUnsafe()) return r;
        HttpResponse out = new HttpResponse(r.status(), r.reason(), r.protocol(), h, r.bodyUnsafe(), r.streaming());
        return body == r.bodyUnsafe() ? out : out.withBody(body);
    }

    /** Rules run on each "Name: value" line; a rule that produces an empty line removes the header. */
    private static HttpHeaders headers(HttpHeaders in, Rule rule) {
        java.util.ArrayList<HttpHeaders.Header> out = new java.util.ArrayList<>();
        boolean changed = false;
        for (HttpHeaders.Header e : in.entries()) {
            String line = e.name() + ": " + e.value();
            String res = rule.pattern().matcher(line).replaceAll(rule.replacement());
            if (res.equals(line)) { out.add(e); continue; }
            changed = true;
            if (res.isEmpty()) continue;
            int c = res.indexOf(':');
            if (c < 0) out.add(new HttpHeaders.Header(res, ""));
            else out.add(new HttpHeaders.Header(res.substring(0, c), res.substring(c + 1).stripLeading()));
        }
        return changed ? new HttpHeaders(out) : in;
    }

    /** Bodies are matched as ISO-8859-1 so every byte round-trips. */
    private static byte[] body(byte[] in, Rule rule) {
        String s = new String(in, StandardCharsets.ISO_8859_1);
        String res = rule.pattern().matcher(s).replaceAll(rule.replacement());
        return res.equals(s) ? in : res.getBytes(StandardCharsets.ISO_8859_1);
    }
}
