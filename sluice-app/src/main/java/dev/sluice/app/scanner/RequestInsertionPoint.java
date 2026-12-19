package dev.sluice.app.scanner;

import dev.sluice.api.scanner.InsertionPoint;
import dev.sluice.core.msg.HttpHeaders;
import dev.sluice.core.msg.HttpRequest;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Concrete insertion point that can rebuild requests with injected payloads. */
public final class RequestInsertionPoint {
    private final InsertionPoint.Type type;
    private final String name;
    private final String baseValue;
    private final HttpRequest baseRequest;

    public RequestInsertionPoint(InsertionPoint.Type type, String name, String baseValue, HttpRequest baseRequest) {
        this.type = type;
        this.name = name;
        this.baseValue = baseValue;
        this.baseRequest = baseRequest;
    }

    public InsertionPoint.Type type() { return type; }
    public String name() { return name; }
    public String baseValue() { return baseValue; }

    public HttpRequest buildRequest(String payload) {
        return switch (type) {
            case URL_PARAMETER -> replaceUrlParam(payload);
            case BODY_PARAMETER -> replaceBodyParam(payload);
            case COOKIE -> replaceCookie(payload);
            case HEADER -> replaceHeader(payload);
            case URL_FILENAME -> replaceUrlFilename(payload);
            case XML_ATTRIBUTE -> replaceXmlAttribute(payload);
            case MULTIPART_PARAM -> replaceMultipartParam(payload);
            case JSON_NESTED -> replaceJsonNested(payload);
            case ENTIRE_BODY -> replaceEntireBody(payload);
            case URL_FOLDER -> replaceUrlFolder(payload);
            default -> baseRequest;
        };
    }

    private HttpRequest replaceUrlParam(String payload) {
        String target = baseRequest.target();
        int qIdx = target.indexOf('?');
        if (qIdx < 0) return baseRequest;
        String path = target.substring(0, qIdx);
        String query = target.substring(qIdx + 1);
        String newQuery = replaceParamValue(query, name, payload);
        return new HttpRequest(baseRequest.method(), path + "?" + newQuery, baseRequest.protocol(),
                baseRequest.headers(), baseRequest.bodyUnsafe(), false);
    }

    private HttpRequest replaceBodyParam(String payload) {
        String body = new String(baseRequest.bodyUnsafe(), StandardCharsets.UTF_8);
        String ct = baseRequest.headers().first("Content-Type").orElse("");
        if (ct.contains("json")) {
            body = replaceJsonValue(body, name, payload);
        } else {
            body = replaceParamValue(body, name, payload);
        }
        return baseRequest.withBody(body.getBytes(StandardCharsets.UTF_8));
    }

    private HttpRequest replaceCookie(String payload) {
        String cookies = baseRequest.headers().first("Cookie").orElse("");
        StringBuilder sb = new StringBuilder();
        for (String part : cookies.split(";")) {
            if (sb.length() > 0) sb.append("; ");
            String trimmed = part.trim();
            int eq = trimmed.indexOf('=');
            if (eq > 0 && trimmed.substring(0, eq).equals(name)) {
                sb.append(name).append("=").append(payload);
            } else {
                sb.append(trimmed);
            }
        }
        return baseRequest.withHeaders(baseRequest.headers().set("Cookie", sb.toString()));
    }

    private HttpRequest replaceHeader(String payload) {
        return baseRequest.withHeaders(baseRequest.headers().set(name, payload));
    }

    private HttpRequest replaceUrlFilename(String payload) {
        String target = baseRequest.target();
        int qIdx = target.indexOf('?');
        String path = qIdx >= 0 ? target.substring(0, qIdx) : target;
        String qs = qIdx >= 0 ? target.substring(qIdx) : "";
        int lastSlash = path.lastIndexOf('/');
        String newPath = lastSlash >= 0 ? path.substring(0, lastSlash + 1) + payload : payload;
        return new HttpRequest(baseRequest.method(), newPath + qs, baseRequest.protocol(),
                baseRequest.headers(), baseRequest.bodyUnsafe(), false);
    }

    private HttpRequest replaceXmlAttribute(String payload) {
        String body = new String(baseRequest.bodyUnsafe(), StandardCharsets.UTF_8);
        // Replace attribute value: name="old" -> name="payload"
        String pattern = "(" + Pattern.quote(name) + "\\s*=\\s*\")[^\"]*\"";
        String replaced = body.replaceFirst(pattern, "$1" + Matcher.quoteReplacement(payload) + "\"");
        return baseRequest.withBody(replaced.getBytes(StandardCharsets.UTF_8));
    }

    private HttpRequest replaceMultipartParam(String payload) {
        String body = new String(baseRequest.bodyUnsafe(), StandardCharsets.UTF_8);
        // Find the part with the matching name and replace its value
        String partPattern = "(Content-Disposition:\\s*form-data;\\s*name=\"" + Pattern.quote(name) + "\"\\s*\r?\n\r?\n)[^\r\n-]*";
        String replaced = body.replaceFirst(partPattern, "$1" + Matcher.quoteReplacement(payload));
        return baseRequest.withBody(replaced.getBytes(StandardCharsets.UTF_8));
    }

    private HttpRequest replaceJsonNested(String payload) {
        String body = new String(baseRequest.bodyUnsafe(), StandardCharsets.UTF_8);
        // name is the leaf key of a dotted path like "user.name"
        String leafKey = name.contains(".") ? name.substring(name.lastIndexOf('.') + 1) : name;
        body = replaceJsonValue(body, leafKey, payload);
        return baseRequest.withBody(body.getBytes(StandardCharsets.UTF_8));
    }

    private HttpRequest replaceEntireBody(String payload) {
        return baseRequest.withBody(payload.getBytes(StandardCharsets.UTF_8));
    }

    private HttpRequest replaceUrlFolder(String payload) {
        String target = baseRequest.target();
        int qIdx = target.indexOf('?');
        String path = qIdx >= 0 ? target.substring(0, qIdx) : target;
        String qs = qIdx >= 0 ? target.substring(qIdx) : "";
        // name holds the 1-based folder index; baseValue holds the original segment
        String[] segments = path.split("/", -1);
        int idx;
        try { idx = Integer.parseInt(name); } catch (NumberFormatException e) { return baseRequest; }
        if (idx >= 0 && idx < segments.length) {
            segments[idx] = payload;
        }
        String newPath = String.join("/", segments);
        return new HttpRequest(baseRequest.method(), newPath + qs, baseRequest.protocol(),
                baseRequest.headers(), baseRequest.bodyUnsafe(), false);
    }

    private static String replaceParamValue(String params, String name, String value) {
        StringBuilder sb = new StringBuilder();
        for (String pair : params.split("&")) {
            if (sb.length() > 0) sb.append("&");
            int eq = pair.indexOf('=');
            if (eq > 0) {
                String k = URLDecoder.decode(pair.substring(0, eq), StandardCharsets.UTF_8);
                if (k.equals(name)) {
                    sb.append(URLEncoder.encode(name, StandardCharsets.UTF_8)).append("=")
                      .append(URLEncoder.encode(value, StandardCharsets.UTF_8));
                } else {
                    sb.append(pair);
                }
            } else {
                sb.append(pair);
            }
        }
        return sb.toString();
    }

    private static String replaceJsonValue(String json, String key, String value) {
        String pattern = "\"" + Pattern.quote(key) + "\"\\s*:\\s*(?:\"[^\"]*\"|\\d+(?:\\.\\d+)?|true|false|null)";
        return json.replaceFirst(pattern, "\"" + key + "\":\"" + escapeJson(value) + "\"");
    }

    private static String escapeJson(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n");
    }

    /** Extract all insertion points from a request. */
    public static List<RequestInsertionPoint> extract(HttpRequest req) {
        List<RequestInsertionPoint> points = new ArrayList<>();

        // URL parameters
        String target = req.target();
        int qIdx = target.indexOf('?');
        if (qIdx >= 0) {
            for (String pair : target.substring(qIdx + 1).split("&")) {
                int eq = pair.indexOf('=');
                if (eq > 0) {
                    String k = URLDecoder.decode(pair.substring(0, eq), StandardCharsets.UTF_8);
                    String v = URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8);
                    points.add(new RequestInsertionPoint(InsertionPoint.Type.URL_PARAMETER, k, v, req));
                }
            }
        }

        // Body parameters
        String ct = req.headers().first("Content-Type").orElse("");
        byte[] body = req.bodyUnsafe();
        if (body.length > 0) {
            String bodyStr = new String(body, StandardCharsets.UTF_8);
            if (ct.contains("x-www-form-urlencoded")) {
                for (String pair : bodyStr.split("&")) {
                    int eq = pair.indexOf('=');
                    if (eq > 0) {
                        String k = URLDecoder.decode(pair.substring(0, eq), StandardCharsets.UTF_8);
                        String v = URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8);
                        points.add(new RequestInsertionPoint(InsertionPoint.Type.BODY_PARAMETER, k, v, req));
                    }
                }
            } else if (ct.contains("json")) {
                extractJsonKeys(bodyStr, req, points);
            }
        }

        // Cookies
        req.headers().first("Cookie").ifPresent(cookies -> {
            for (String part : cookies.split(";")) {
                String trimmed = part.trim();
                int eq = trimmed.indexOf('=');
                if (eq > 0) {
                    points.add(new RequestInsertionPoint(InsertionPoint.Type.COOKIE,
                            trimmed.substring(0, eq), trimmed.substring(eq + 1), req));
                }
            }
        });

        // XML attributes (when Content-Type is XML)
        if (body.length > 0 && (ct.contains("xml") || ct.contains("text/xml") || ct.contains("application/xml"))) {
            String bodyStr2 = new String(body, StandardCharsets.UTF_8);
            Pattern xmlAttr = Pattern.compile("(\\w+)\\s*=\\s*\"([^\"]*)\"");
            Matcher xmlMatcher = xmlAttr.matcher(bodyStr2);
            while (xmlMatcher.find()) {
                String attrName = xmlMatcher.group(1);
                String attrValue = xmlMatcher.group(2);
                // Skip common non-value attributes
                if (!attrName.equalsIgnoreCase("xmlns") && !attrName.equalsIgnoreCase("version")
                        && !attrName.equalsIgnoreCase("encoding")) {
                    points.add(new RequestInsertionPoint(InsertionPoint.Type.XML_ATTRIBUTE, attrName, attrValue, req));
                }
            }
        }

        // Multipart form-data parameters
        if (body.length > 0 && ct.contains("multipart/form-data")) {
            String bodyStr2 = new String(body, StandardCharsets.UTF_8);
            Pattern partName = Pattern.compile("Content-Disposition:\\s*form-data;\\s*name=\"([^\"]+)\"(?:;\\s*filename=\"[^\"]*\")?\\s*\r?\n(?:[^\r\n]+\r?\n)*\r?\n([^\r\n-]*)", Pattern.CASE_INSENSITIVE);
            Matcher partMatcher = partName.matcher(bodyStr2);
            while (partMatcher.find()) {
                String paramName = partMatcher.group(1);
                String paramValue = partMatcher.group(2);
                points.add(new RequestInsertionPoint(InsertionPoint.Type.MULTIPART_PARAM, paramName, paramValue, req));
            }
        }

        // JSON nested values (dotted key paths)
        if (body.length > 0 && ct.contains("json")) {
            String bodyStr2 = new String(body, StandardCharsets.UTF_8);
            extractJsonNested(bodyStr2, "", req, points);
        }

        // Entire body
        if (body.length > 0) {
            points.add(new RequestInsertionPoint(InsertionPoint.Type.ENTIRE_BODY,
                    "body", new String(body, StandardCharsets.UTF_8), req));
        }

        // URL filename
        String path = qIdx >= 0 ? target.substring(0, qIdx) : target;
        int lastSlash = path.lastIndexOf('/');
        if (lastSlash >= 0 && lastSlash < path.length() - 1) {
            points.add(new RequestInsertionPoint(InsertionPoint.Type.URL_FILENAME,
                    "filename", path.substring(lastSlash + 1), req));
        }

        // URL path folders
        String[] segments = path.split("/", -1);
        for (int i = 1; i < segments.length; i++) {
            if (!segments[i].isEmpty()) {
                // Skip the last segment (that's the filename)
                if (i < segments.length - 1 || path.endsWith("/")) {
                    points.add(new RequestInsertionPoint(InsertionPoint.Type.URL_FOLDER,
                            String.valueOf(i), segments[i], req));
                }
            }
        }

        return points;
    }

    private static void extractJsonNested(String json, String prefix, HttpRequest req, List<RequestInsertionPoint> points) {
        // Simple recursive extraction of nested JSON string values with dotted key paths
        int i = 0;
        int braceDepth = 0;
        boolean inObject = false;
        while (i < json.length()) {
            char c = json.charAt(i);
            if (c == '{') { braceDepth++; inObject = true; }
            else if (c == '}') { braceDepth--; }
            if (!inObject) { i++; continue; }

            int keyStart = json.indexOf('"', i);
            if (keyStart < 0) break;
            int keyEnd = json.indexOf('"', keyStart + 1);
            if (keyEnd < 0) break;
            String key = json.substring(keyStart + 1, keyEnd);
            int colon = json.indexOf(':', keyEnd + 1);
            if (colon < 0) break;
            int valStart = colon + 1;
            while (valStart < json.length() && json.charAt(valStart) == ' ') valStart++;
            if (valStart >= json.length()) break;

            String fullKey = prefix.isEmpty() ? key : prefix + "." + key;

            if (json.charAt(valStart) == '"') {
                int valEnd = json.indexOf('"', valStart + 1);
                if (valEnd > 0) {
                    String val = json.substring(valStart + 1, valEnd);
                    if (fullKey.contains(".")) {
                        points.add(new RequestInsertionPoint(InsertionPoint.Type.JSON_NESTED, fullKey, val, req));
                    }
                    i = valEnd + 1;
                    continue;
                }
            } else if (json.charAt(valStart) == '{') {
                // Find matching closing brace
                int depth = 0;
                int objStart = valStart;
                int objEnd = valStart;
                for (int j = valStart; j < json.length(); j++) {
                    if (json.charAt(j) == '{') depth++;
                    else if (json.charAt(j) == '}') { depth--; if (depth == 0) { objEnd = j + 1; break; } }
                }
                if (objEnd > objStart) {
                    extractJsonNested(json.substring(objStart, objEnd), fullKey, req, points);
                    i = objEnd;
                    continue;
                }
            }
            i = colon + 1;
        }
    }

    private static void extractJsonKeys(String json, HttpRequest req, List<RequestInsertionPoint> points) {
        int i = 0;
        while (i < json.length()) {
            int keyStart = json.indexOf('"', i);
            if (keyStart < 0) break;
            int keyEnd = json.indexOf('"', keyStart + 1);
            if (keyEnd < 0) break;
            String key = json.substring(keyStart + 1, keyEnd);
            int colon = json.indexOf(':', keyEnd + 1);
            if (colon < 0) break;
            int valStart = colon + 1;
            while (valStart < json.length() && json.charAt(valStart) == ' ') valStart++;
            if (valStart < json.length() && json.charAt(valStart) == '"') {
                int valEnd = json.indexOf('"', valStart + 1);
                if (valEnd > 0) {
                    String val = json.substring(valStart + 1, valEnd);
                    points.add(new RequestInsertionPoint(InsertionPoint.Type.BODY_PARAMETER, key, val, req));
                    i = valEnd + 1;
                    continue;
                }
            }
            i = colon + 1;
        }
    }
}
