package dev.sluice.app.mcp;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * Model Context Protocol server over stdio. Exposes Sluice tools to AI assistants.
 * Protocol: JSON-RPC 2.0 over newline-delimited JSON on stdin/stdout.
 */
public final class McpServer {
    private final Map<String, Function<Map<String, Object>, Object>> tools = new ConcurrentHashMap<>();
    private volatile boolean running;
    private Thread thread;

    public McpServer() {
        registerDefaultTools();
    }

    private void registerDefaultTools() {
        tools.put("get_proxy_history", args -> Map.of("status", "ok", "entries", List.of()));
        tools.put("send_request", args -> {
            String method = (String) args.getOrDefault("method", "GET");
            String url = (String) args.getOrDefault("url", "");
            return Map.of("status", "ok", "method", method, "url", url);
        });
        tools.put("get_site_map", args -> Map.of("status", "ok", "entries", List.of()));
        tools.put("get_scan_issues", args -> Map.of("status", "ok", "issues", List.of()));
        tools.put("start_scan", args -> Map.of("status", "ok", "message", "scan started"));
        tools.put("get_collaborator_interactions", args -> Map.of("status", "ok", "interactions", List.of()));
        tools.put("decode", args -> {
            String input = (String) args.getOrDefault("input", "");
            String encoding = (String) args.getOrDefault("encoding", "base64");
            return Map.of("status", "ok", "result", input);
        });
    }

    public void registerTool(String name, Function<Map<String, Object>, Object> handler) {
        tools.put(name, handler);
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
                out.println(response);
            }
        } catch (Exception e) {
            if (running) e.printStackTrace();
        }
    }

    public String handleRequest(String json) {
        try {
            // Minimal JSON parser for MCP requests
            if (json.contains("\"method\"") && json.contains("\"initialize\"")) {
                return jsonRpcResult(extractId(json), Map.of(
                    "protocolVersion", "2024-11-05",
                    "serverInfo", Map.of("name", "sluice", "version", "0.1.0"),
                    "capabilities", Map.of("tools", Map.of())));
            }
            if (json.contains("\"method\"") && json.contains("\"tools/list\"")) {
                var toolList = tools.keySet().stream()
                    .map(name -> Map.of("name", name, "description", "Sluice tool: " + name,
                            "inputSchema", Map.of("type", "object")))
                    .toList();
                return jsonRpcResult(extractId(json), Map.of("tools", toolList));
            }
            if (json.contains("\"method\"") && json.contains("\"tools/call\"")) {
                String toolName = extractString(json, "name");
                var handler = tools.get(toolName);
                if (handler == null) {
                    return jsonRpcError(extractId(json), -32601, "Unknown tool: " + toolName);
                }
                Object result = handler.apply(Map.of());
                return jsonRpcResult(extractId(json), Map.of(
                    "content", List.of(Map.of("type", "text", "text", toJson(result)))));
            }
            if (json.contains("\"method\"") && json.contains("\"notifications/initialized\"")) {
                return "";
            }
            return jsonRpcError(extractId(json), -32601, "Method not found");
        } catch (Exception e) {
            return jsonRpcError("null", -32603, e.getMessage());
        }
    }

    private static String extractId(String json) {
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
        while (end < json.length() && Character.isDigit(json.charAt(end))) end++;
        return json.substring(start, end);
    }

    private static String extractString(String json, String key) {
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

    private static String jsonRpcResult(String id, Object result) {
        return "{\"jsonrpc\":\"2.0\",\"id\":" + id + ",\"result\":" + toJson(result) + "}";
    }

    private static String jsonRpcError(String id, int code, String message) {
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
        return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r");
    }
}
