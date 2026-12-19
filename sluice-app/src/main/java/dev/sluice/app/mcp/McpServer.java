package dev.sluice.app.mcp;

import dev.sluice.app.MainWindow;
import dev.sluice.app.tools.ProxyPanel;
import dev.sluice.core.msg.HttpRequest;
import dev.sluice.core.msg.HttpResponse;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * Model Context Protocol server over stdio. Exposes Sluice tools to AI assistants.
 * Protocol: JSON-RPC 2.0 over newline-delimited JSON on stdin/stdout.
 */
public final class McpServer {
    private final Map<String, ToolDef> tools = new LinkedHashMap<>();
    private volatile boolean running;
    private Thread thread;
    private MainWindow main;

    public McpServer() {
        registerDefaultTools();
    }

    public McpServer(MainWindow main) {
        this.main = main;
        registerDefaultTools();
    }

    public void setMainWindow(MainWindow main) {
        this.main = main;
    }

    private void registerDefaultTools() {
        tools.put("get_proxy_history", new ToolDef(
            "Get HTTP proxy history entries with request/response details",
            Map.of("type", "object", "properties", Map.of(
                "limit", Map.of("type", "integer", "description", "Max entries to return (default 50)"),
                "filter", Map.of("type", "string", "description", "Filter by URL substring"))),
            this::getProxyHistory));

        tools.put("get_request_detail", new ToolDef(
            "Get full request and response for a specific proxy history entry by index",
            Map.of("type", "object", "properties", Map.of(
                "index", Map.of("type", "integer", "description", "History entry index (1-based)"))),
            this::getRequestDetail));

        tools.put("send_to_repeater", new ToolDef(
            "Send a proxy history entry to Repeater for manual testing",
            Map.of("type", "object", "properties", Map.of(
                "index", Map.of("type", "integer", "description", "History entry index (1-based)"))),
            this::sendToRepeater));

        tools.put("send_to_intruder", new ToolDef(
            "Send a proxy history entry to Intruder for automated attacks",
            Map.of("type", "object", "properties", Map.of(
                "index", Map.of("type", "integer", "description", "History entry index (1-based)"))),
            this::sendToIntruder));

        tools.put("get_site_map", new ToolDef(
            "Get the target site map tree showing discovered URLs",
            Map.of("type", "object", "properties", Map.of(
                "host", Map.of("type", "string", "description", "Filter by hostname"))),
            this::getSiteMap));

        tools.put("get_scan_issues", new ToolDef(
            "Get vulnerability scan issues found by passive and active scanning",
            Map.of("type", "object", "properties", Map.of(
                "severity", Map.of("type", "string", "description", "Filter by severity: High, Medium, Low, Information"))),
            this::getScanIssues));

        tools.put("start_active_scan", new ToolDef(
            "Start an active vulnerability scan against proxy history entries",
            Map.of("type", "object", "properties", Map.of()),
            this::startActiveScan));

        tools.put("get_cookies", new ToolDef(
            "Get all cookies stored in the cookie jar",
            Map.of("type", "object", "properties", Map.of(
                "domain", Map.of("type", "string", "description", "Filter by domain"))),
            this::getCookies));

        tools.put("decode", new ToolDef(
            "Decode or encode a string using common encodings",
            Map.of("type", "object", "properties", Map.of(
                "input", Map.of("type", "string", "description", "The string to encode/decode"),
                "operation", Map.of("type", "string", "description", "Operation: base64_decode, base64_encode, url_decode, url_encode, html_decode, html_encode, md5, sha1, sha256")),
                "required", List.of("input", "operation")),
            this::decode));

        tools.put("get_intercept_status", new ToolDef(
            "Check if request interception is currently enabled",
            Map.of("type", "object", "properties", Map.of()),
            this::getInterceptStatus));
    }

    record ToolDef(String description, Map<String, Object> inputSchema, Function<Map<String, Object>, Object> handler) {}

    public void registerTool(String name, String description, Function<Map<String, Object>, Object> handler) {
        tools.put(name, new ToolDef(description, Map.of("type", "object"), handler));
    }

    public void start() {
        running = true;
        thread = new Thread(this::loop, "mcp-server");
        thread.setDaemon(true);
        thread.start();
    }

    public void stop() {
        running = false;
        if (thread != null) thread.interrupt();
    }

    private void loop() {
        try {
            BufferedReader in = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
            PrintStream out = new PrintStream(System.out, true, StandardCharsets.UTF_8);
            while (running) {
                String line = in.readLine();
                if (line == null) break;
                line = line.trim();
                if (line.isEmpty()) continue;
                String response = handleRequest(line);
                if (!response.isEmpty()) out.println(response);
            }
        } catch (Exception e) {
            if (running) e.printStackTrace();
        }
    }

    public String handleRequest(String json) {
        try {
            if (json.contains("\"method\"") && json.contains("\"initialize\"")) {
                return jsonRpcResult(extractId(json), Map.of(
                    "protocolVersion", "2024-11-05",
                    "serverInfo", Map.of("name", "sluice", "version", "0.1.1"),
                    "capabilities", Map.of("tools", Map.of())));
            }
            if (json.contains("\"method\"") && json.contains("\"tools/list\"")) {
                var toolList = tools.entrySet().stream()
                    .map(e -> Map.of("name", e.getKey(),
                            "description", e.getValue().description(),
                            "inputSchema", e.getValue().inputSchema()))
                    .toList();
                return jsonRpcResult(extractId(json), Map.of("tools", toolList));
            }
            if (json.contains("\"method\"") && json.contains("\"tools/call\"")) {
                String toolName = extractString(json, "name");
                var def = tools.get(toolName);
                if (def == null) {
                    return jsonRpcError(extractId(json), -32601, "Unknown tool: " + toolName);
                }
                Map<String, Object> args = extractArguments(json);
                Object result = def.handler().apply(args);
                return jsonRpcResult(extractId(json), Map.of(
                    "content", List.of(Map.of("type", "text", "text", toJson(result)))));
            }
            if (json.contains("\"method\"") && json.contains("\"notifications/")) {
                return "";
            }
            return jsonRpcError(extractId(json), -32601, "Method not found");
        } catch (Exception e) {
            return jsonRpcError("null", -32603, e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName());
        }
    }

    // ===== Tool implementations =====

    private Object getProxyHistory(Map<String, Object> args) {
        if (main == null || main.proxyPanel() == null) return Map.of("error", "Sluice not initialized");
        var entries = main.proxyPanel().entries();
        int limit = args.containsKey("limit") ? ((Number) args.get("limit")).intValue() : 50;
        String filter = (String) args.getOrDefault("filter", "");

        List<Map<String, Object>> result = new ArrayList<>();
        int count = 0;
        for (int i = entries.size() - 1; i >= 0 && count < limit; i--) {
            var e = entries.get(i);
            String url = e.req().target();
            if (!filter.isEmpty() && !url.contains(filter)) continue;
            String host = e.req().headers().first("Host").orElse("-");
            int status = e.resp() != null ? e.resp().status() : 0;
            int length = e.resp() != null ? e.resp().bodyUnsafe().length : 0;
            result.add(Map.of(
                "index", i + 1,
                "method", e.req().method(),
                "url", url,
                "host", host,
                "status", status,
                "length", length,
                "tls", e.meta().tls().isPresent()));
            count++;
        }
        return Map.of("total", entries.size(), "entries", result);
    }

    private Object getRequestDetail(Map<String, Object> args) {
        if (main == null || main.proxyPanel() == null) return Map.of("error", "Sluice not initialized");
        int index = args.containsKey("index") ? ((Number) args.get("index")).intValue() : 0;
        var entries = main.proxyPanel().entries();
        if (index < 1 || index > entries.size()) return Map.of("error", "Index out of range (1-" + entries.size() + ")");
        var e = entries.get(index - 1);
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("method", e.req().method());
        detail.put("url", e.req().target());
        detail.put("request_headers", headersToList(e.req().headers()));
        detail.put("request_body", new String(e.req().bodyUnsafe(), StandardCharsets.UTF_8));
        if (e.resp() != null) {
            detail.put("status", e.resp().status());
            detail.put("response_headers", headersToList(e.resp().headers()));
            String respBody = new String(e.resp().bodyUnsafe(), StandardCharsets.UTF_8);
            if (respBody.length() > 10000) respBody = respBody.substring(0, 10000) + "... (truncated)";
            detail.put("response_body", respBody);
        }
        return detail;
    }

    private Object sendToRepeater(Map<String, Object> args) {
        if (main == null || main.proxyPanel() == null) return Map.of("error", "Sluice not initialized");
        int index = args.containsKey("index") ? ((Number) args.get("index")).intValue() : 0;
        var entries = main.proxyPanel().entries();
        if (index < 1 || index > entries.size()) return Map.of("error", "Index out of range");
        javax.swing.SwingUtilities.invokeLater(() -> main.sendToRepeater(entries.get(index - 1).req()));
        return Map.of("status", "ok", "message", "Sent entry #" + index + " to Repeater");
    }

    private Object sendToIntruder(Map<String, Object> args) {
        if (main == null || main.proxyPanel() == null) return Map.of("error", "Sluice not initialized");
        int index = args.containsKey("index") ? ((Number) args.get("index")).intValue() : 0;
        var entries = main.proxyPanel().entries();
        if (index < 1 || index > entries.size()) return Map.of("error", "Index out of range");
        javax.swing.SwingUtilities.invokeLater(() -> main.sendToIntruder(entries.get(index - 1).req()));
        return Map.of("status", "ok", "message", "Sent entry #" + index + " to Intruder");
    }

    private Object getSiteMap(Map<String, Object> args) {
        if (main == null || main.proxyPanel() == null) return Map.of("error", "Sluice not initialized");
        var entries = main.proxyPanel().entries();
        String hostFilter = (String) args.getOrDefault("host", "");
        Set<String> urls = new LinkedHashSet<>();
        for (var e : entries) {
            String host = e.req().headers().first("Host").orElse("");
            if (!hostFilter.isEmpty() && !host.contains(hostFilter)) continue;
            String scheme = e.meta().tls().isPresent() ? "https" : "http";
            urls.add(scheme + "://" + host + e.req().target().split("\\?")[0]);
        }
        return Map.of("urls", new ArrayList<>(urls), "count", urls.size());
    }

    private Object getScanIssues(Map<String, Object> args) {
        if (main == null || main.scanner() == null) return Map.of("error", "Sluice not initialized");
        String severity = (String) args.getOrDefault("severity", "");
        var issues = main.scanner().issues();
        List<Map<String, Object>> result = new ArrayList<>();
        for (var issue : issues) {
            if (!severity.isEmpty() && !issue.severity().name().equalsIgnoreCase(severity)) continue;
            result.add(Map.of(
                "name", issue.name(),
                "severity", issue.severity().name(),
                "confidence", issue.confidence().name(),
                "url", issue.url(),
                "detail", issue.detail() != null ? issue.detail() : ""));
        }
        return Map.of("issues", result, "count", result.size());
    }

    private Object startActiveScan(Map<String, Object> args) {
        if (main == null || main.scannerPanel() == null) return Map.of("error", "Sluice not initialized");
        javax.swing.SwingUtilities.invokeLater(() -> main.scannerPanel().startActiveScan());
        return Map.of("status", "ok", "message", "Active scan started");
    }

    private Object getCookies(Map<String, Object> args) {
        if (main == null || main.cookieJar() == null) return Map.of("error", "Sluice not initialized");
        String domain = (String) args.getOrDefault("domain", "");
        var cookies = main.cookieJar().allCookies();
        List<Map<String, Object>> result = new ArrayList<>();
        for (var c : cookies) {
            if (!domain.isEmpty() && !c.domain().contains(domain)) continue;
            result.add(Map.of(
                "name", c.name(),
                "value", c.value(),
                "domain", c.domain(),
                "path", c.path() != null ? c.path() : "/",
                "secure", c.secure(),
                "httpOnly", c.httpOnly()));
        }
        return Map.of("cookies", result, "count", result.size());
    }

    private Object decode(Map<String, Object> args) {
        String input = (String) args.getOrDefault("input", "");
        String op = (String) args.getOrDefault("operation", "base64_decode");
        try {
            String result = switch (op) {
                case "base64_decode" -> new String(Base64.getDecoder().decode(input), StandardCharsets.UTF_8);
                case "base64_encode" -> Base64.getEncoder().encodeToString(input.getBytes(StandardCharsets.UTF_8));
                case "url_decode" -> java.net.URLDecoder.decode(input, StandardCharsets.UTF_8);
                case "url_encode" -> java.net.URLEncoder.encode(input, StandardCharsets.UTF_8);
                case "html_decode" -> input.replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&#x27;", "'");
                case "html_encode" -> input.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#x27;");
                case "md5" -> hex(java.security.MessageDigest.getInstance("MD5").digest(input.getBytes(StandardCharsets.UTF_8)));
                case "sha1" -> hex(java.security.MessageDigest.getInstance("SHA-1").digest(input.getBytes(StandardCharsets.UTF_8)));
                case "sha256" -> hex(java.security.MessageDigest.getInstance("SHA-256").digest(input.getBytes(StandardCharsets.UTF_8)));
                default -> "Unknown operation: " + op;
            };
            return Map.of("result", result, "operation", op);
        } catch (Exception e) {
            return Map.of("error", e.getMessage());
        }
    }

    private Object getInterceptStatus(Map<String, Object> args) {
        if (main == null || main.interceptQueue() == null) return Map.of("error", "Sluice not initialized");
        return Map.of("intercepting", main.interceptQueue().enabled(),
                       "pending_requests", main.interceptQueue().pendingRequests().size(),
                       "pending_responses", main.interceptQueue().pendingResponses().size());
    }

    // ===== Helpers =====

    private static List<Map<String, String>> headersToList(dev.sluice.core.msg.HttpHeaders headers) {
        return headers.entries().stream()
            .map(h -> Map.of("name", h.name(), "value", h.value()))
            .toList();
    }

    private static String hex(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) sb.append(String.format("%02x", b));
        return sb.toString();
    }

    static String extractId(String json) {
        int idx = json.indexOf("\"id\"");
        if (idx < 0) return "null";
        int colon = json.indexOf(':', idx + 4);
        if (colon < 0) return "null";
        int start = colon + 1;
        while (start < json.length() && json.charAt(start) == ' ') start++;
        if (start < json.length() && json.charAt(start) == '"') {
            int end = json.indexOf('"', start + 1);
            return "\"" + json.substring(start + 1, end) + "\"";
        }
        int end = start;
        while (end < json.length() && (Character.isDigit(json.charAt(end)) || json.charAt(end) == '-')) end++;
        return json.substring(start, end);
    }

    static String extractString(String json, String key) {
        String search = "\"" + key + "\"";
        int idx = json.indexOf(search);
        if (idx < 0) return "";
        int colon = json.indexOf(':', idx + search.length());
        if (colon < 0) return "";
        int qStart = json.indexOf('"', colon + 1);
        if (qStart < 0) return "";
        int qEnd = json.indexOf('"', qStart + 1);
        return json.substring(qStart + 1, qEnd);
    }

    public static Map<String, Object> extractArguments(String json) {
        Map<String, Object> args = new LinkedHashMap<>();
        int paramsIdx = json.indexOf("\"arguments\"");
        if (paramsIdx < 0) paramsIdx = json.indexOf("\"params\"");
        if (paramsIdx < 0) return args;

        int braceStart = json.indexOf('{', paramsIdx);
        if (braceStart < 0) return args;

        // Find the matching closing brace for the inner args object
        // Skip the outer params object — find "name" first, then args after it
        int nameIdx = json.indexOf("\"name\"", paramsIdx);
        if (nameIdx >= 0) {
            int afterName = json.indexOf(',', nameIdx);
            if (afterName < 0) afterName = nameIdx;
            int argsIdx = json.indexOf("\"arguments\"", afterName);
            if (argsIdx >= 0) {
                braceStart = json.indexOf('{', argsIdx);
            }
        }
        if (braceStart < 0) return args;

        int depth = 0;
        int braceEnd = -1;
        for (int i = braceStart; i < json.length(); i++) {
            if (json.charAt(i) == '{') depth++;
            else if (json.charAt(i) == '}') {
                depth--;
                if (depth == 0) { braceEnd = i; break; }
            }
        }
        if (braceEnd < 0) return args;

        String inner = json.substring(braceStart + 1, braceEnd).trim();
        if (inner.isEmpty()) return args;

        // Simple key-value extraction for flat objects
        int pos = 0;
        while (pos < inner.length()) {
            int keyStart = inner.indexOf('"', pos);
            if (keyStart < 0) break;
            int keyEnd = inner.indexOf('"', keyStart + 1);
            if (keyEnd < 0) break;
            String key = inner.substring(keyStart + 1, keyEnd);

            int colonPos = inner.indexOf(':', keyEnd + 1);
            if (colonPos < 0) break;

            int valStart = colonPos + 1;
            while (valStart < inner.length() && inner.charAt(valStart) == ' ') valStart++;

            if (valStart >= inner.length()) break;

            if (inner.charAt(valStart) == '"') {
                int valEnd = inner.indexOf('"', valStart + 1);
                if (valEnd < 0) break;
                args.put(key, inner.substring(valStart + 1, valEnd));
                pos = valEnd + 1;
            } else {
                int valEnd = valStart;
                while (valEnd < inner.length() && inner.charAt(valEnd) != ',' && inner.charAt(valEnd) != '}') valEnd++;
                String val = inner.substring(valStart, valEnd).trim();
                if (val.equals("true")) args.put(key, true);
                else if (val.equals("false")) args.put(key, false);
                else if (val.equals("null")) args.put(key, null);
                else {
                    try { args.put(key, Integer.parseInt(val)); }
                    catch (NumberFormatException e) {
                        try { args.put(key, Double.parseDouble(val)); }
                        catch (NumberFormatException e2) { args.put(key, val); }
                    }
                }
                pos = valEnd;
            }
            int nextComma = inner.indexOf(',', pos);
            pos = nextComma >= 0 ? nextComma + 1 : inner.length();
        }
        return args;
    }

    static String jsonRpcResult(String id, Object result) {
        return "{\"jsonrpc\":\"2.0\",\"id\":" + id + ",\"result\":" + toJson(result) + "}";
    }

    static String jsonRpcError(String id, int code, String message) {
        return "{\"jsonrpc\":\"2.0\",\"id\":" + id + ",\"error\":{\"code\":" + code
                + ",\"message\":\"" + escape(message) + "\"}}";
    }

    @SuppressWarnings("unchecked")
    static String toJson(Object obj) {
        if (obj == null) return "null";
        if (obj instanceof String s) return "\"" + escape(s) + "\"";
        if (obj instanceof Number n) return n.toString();
        if (obj instanceof Boolean b) return b.toString();
        if (obj instanceof Map<?, ?> m) {
            StringBuilder sb = new StringBuilder("{");
            boolean first = true;
            for (var e : ((Map<String, Object>) m).entrySet()) {
                if (!first) sb.append(",");
                sb.append("\"").append(escape(e.getKey())).append("\":").append(toJson(e.getValue()));
                first = false;
            }
            return sb.append("}").toString();
        }
        if (obj instanceof List<?> l) {
            StringBuilder sb = new StringBuilder("[");
            for (int i = 0; i < l.size(); i++) {
                if (i > 0) sb.append(",");
                sb.append(toJson(l.get(i)));
            }
            return sb.append("]").toString();
        }
        return "\"" + escape(obj.toString()) + "\"";
    }

    private static String escape(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r").replace("\t", "\\t");
    }
}
