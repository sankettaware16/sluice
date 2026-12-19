package dev.sluice.core.msg;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Parameter extraction: query, url-encoded body, cookies, multipart. Values are decoded. */
public final class Params {
    private Params() { }

    public static List<Param> query(String q) { return pairs(q, Param.Type.QUERY); }

    public static List<Param> form(String body) { return pairs(body, Param.Type.BODY_FORM); }

    private static List<Param> pairs(String s, Param.Type type) {
        List<Param> out = new ArrayList<>();
        if (s == null || s.isEmpty()) return out;
        for (String part : s.split("&")) {
            if (part.isEmpty()) continue;
            int eq = part.indexOf('=');
            String n = eq < 0 ? part : part.substring(0, eq);
            String v = eq < 0 ? "" : part.substring(eq + 1);
            out.add(new Param(type, dec(n), dec(v)));
        }
        return out;
    }

    private static String dec(String s) {
        try { return URLDecoder.decode(s, StandardCharsets.UTF_8); } catch (IllegalArgumentException e) { return s; }
    }

    /** Parses all Cookie headers ("a=1; b=2"). */
    public static List<Param> cookies(HttpHeaders headers) {
        List<Param> out = new ArrayList<>();
        for (String line : headers.all("Cookie")) {
            for (String c : line.split(";")) {
                String t = c.trim();
                if (t.isEmpty()) continue;
                int eq = t.indexOf('=');
                out.add(new Param(Param.Type.COOKIE, eq < 0 ? t : t.substring(0, eq), eq < 0 ? "" : t.substring(eq + 1)));
            }
        }
        return out;
    }

    /** Text parts of a multipart/form-data body; file parts are returned with their filename as value marker-free (value = content). */
    public static List<Param> multipart(String contentType, byte[] body) {
        List<Param> out = new ArrayList<>();
        if (contentType == null) return out;
        int b = contentType.toLowerCase().indexOf("boundary=");
        if (b < 0) return out;
        String boundary = contentType.substring(b + 9).replace("\"", "").split(";")[0].trim();
        String text = new String(body, StandardCharsets.ISO_8859_1);
        for (String part : text.split("--" + java.util.regex.Pattern.quote(boundary))) {
            int sep = part.indexOf("\r\n\r\n");
            if (sep < 0) continue;
            String head = part.substring(0, sep);
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("name=\"([^\"]*)\"").matcher(head);
            if (!m.find()) continue;
            String val = part.substring(sep + 4);
            if (val.endsWith("\r\n")) val = val.substring(0, val.length() - 2);
            out.add(new Param(Param.Type.MULTIPART, m.group(1), val));
        }
        return out;
    }
}
