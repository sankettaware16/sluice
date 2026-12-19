package dev.sluice.core.store;

import java.util.LinkedHashMap;
import java.util.Map;

/** Minimal flat string-to-string JSON object codec for config files. */
final class ConfigJson {
    private ConfigJson() { }

    static String write(Map<String, String> m) {
        StringBuilder sb = new StringBuilder("{");
        boolean first = true;
        for (Map.Entry<String, String> e : m.entrySet()) {
            if (!first) sb.append(',');
            first = false;
            quote(sb, e.getKey()); sb.append(':'); quote(sb, e.getValue());
        }
        return sb.append('}').toString();
    }

    private static void quote(StringBuilder sb, String s) {
        sb.append('"');
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> { if (c < 0x20) sb.append(String.format("\\u%04x", (int) c)); else sb.append(c); }
            }
        }
        sb.append('"');
    }

    static Map<String, String> read(String json) {
        Map<String, String> out = new LinkedHashMap<>();
        int[] i = {0};
        ws(json, i);
        expect(json, i, '{');
        ws(json, i);
        if (peek(json, i) == '}') { i[0]++; end(json, i); return out; }
        while (true) {
            ws(json, i);
            String k = string(json, i);
            ws(json, i); expect(json, i, ':'); ws(json, i);
            out.put(k, string(json, i));
            ws(json, i);
            char c = next(json, i);
            if (c == '}') break;
            if (c != ',') throw new IllegalArgumentException("Expected ',' or '}' at " + (i[0] - 1));
        }
        end(json, i);
        return out;
    }

    private static void end(String j, int[] i) { ws(j, i); if (i[0] != j.length()) throw new IllegalArgumentException("Trailing data at " + i[0]); }
    private static char peek(String j, int[] i) { if (i[0] >= j.length()) throw new IllegalArgumentException("Unexpected end"); return j.charAt(i[0]); }
    private static char next(String j, int[] i) { char c = peek(j, i); i[0]++; return c; }
    private static void expect(String j, int[] i, char c) { if (next(j, i) != c) throw new IllegalArgumentException("Expected '" + c + "' at " + (i[0] - 1)); }
    private static void ws(String j, int[] i) { while (i[0] < j.length() && Character.isWhitespace(j.charAt(i[0]))) i[0]++; }

    private static String string(String j, int[] i) {
        expect(j, i, '"');
        StringBuilder sb = new StringBuilder();
        while (true) {
            char c = next(j, i);
            if (c == '"') return sb.toString();
            if (c != '\\') { sb.append(c); continue; }
            char e = next(j, i);
            switch (e) {
                case '"', '\\', '/' -> sb.append(e);
                case 'n' -> sb.append('\n');
                case 'r' -> sb.append('\r');
                case 't' -> sb.append('\t');
                case 'u' -> { sb.append((char) Integer.parseInt(j.substring(i[0], i[0] + 4), 16)); i[0] += 4; }
                default -> throw new IllegalArgumentException("Bad escape \\" + e);
            }
        }
    }
}
