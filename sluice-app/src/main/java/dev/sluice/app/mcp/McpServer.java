package dev.sluice.app.mcp;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonArray;
import com.google.gson.JsonPrimitive;
import dev.sluice.app.MainWindow;
import dev.sluice.app.scanner.Crawler;
import dev.sluice.app.tools.ProxyPanel;
import dev.sluice.core.msg.HttpHeaders;
import dev.sluice.core.msg.HttpRequest;
import dev.sluice.core.msg.HttpResponse;
import dev.sluice.core.msg.Protocol;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Model Context Protocol server over stdio. Exposes Sluice tools to AI assistants.
 * Protocol: JSON-RPC 2.0 over newline-delimited JSON on stdin/stdout.
 * Supports progress notifications for long-running tools via notifications/progress.
 */
public final class McpServer {
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    private final Map<String, ToolDef> tools = new LinkedHashMap<>();
    private volatile boolean running;
    private Thread thread;
    private MainWindow main;
    private volatile PrintStream out;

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
        // --- Original 10 tools ---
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

        // --- New tools ---
        tools.put("search_responses", new ToolDef(
            "Search proxy history response bodies for a regex pattern",
            Map.of("type", "object", "properties", Map.of(
                "pattern", Map.of("type", "string", "description", "Regex pattern to search for"),
                "limit", Map.of("type", "integer", "description", "Max results (default 20)")),
                "required", List.of("pattern")),
            this::searchResponses));

        tools.put("get_target_scope", new ToolDef(
            "Get the current target scope include/exclude rules",
            Map.of("type", "object", "properties", Map.of()),
            this::getTargetScope));

        tools.put("add_to_scope", new ToolDef(
            "Add a host or URL to the target scope",
            Map.of("type", "object", "properties", Map.of(
                "url", Map.of("type", "string", "description", "URL or host to add to scope")),
                "required", List.of("url")),
            this::addToScope));

        tools.put("crawl_target", new ToolDef(
            "Crawl a target URL to discover pages and endpoints",
            Map.of("type", "object", "properties", Map.of(
                "url", Map.of("type", "string", "description", "Seed URL to start crawling"),
                "depth", Map.of("type", "integer", "description", "Max crawl depth (default 2)")),
                "required", List.of("url")),
            this::crawlTarget));

        tools.put("export_scan_report", new ToolDef(
            "Generate an HTML scan report from current issues and return it",
            Map.of("type", "object", "properties", Map.of(
                "format", Map.of("type", "string", "description", "Report format: html or xml (default html)"))),
            this::exportScanReport));

        tools.put("get_session_cookies", new ToolDef(
            "Get cookies for a domain formatted for session analysis (name, value, flags, expiry)",
            Map.of("type", "object", "properties", Map.of(
                "domain", Map.of("type", "string", "description", "Domain to get session cookies for")),
                "required", List.of("domain")),
            this::getSessionCookies));

        tools.put("run_macro", new ToolDef(
            "Execute a macro (sequence of GET requests) for session setup, chaining cookies",
            Map.of("type", "object", "properties", Map.of(
                "urls", Map.of("type", "array", "description", "Ordered list of URLs to request", "items", Map.of("type", "string"))),
                "required", List.of("urls")),
            this::runMacro));

        tools.put("compare_responses", new ToolDef(
            "Compare two proxy history entries, showing differences in status, headers, and body",
            Map.of("type", "object", "properties", Map.of(
                "index1", Map.of("type", "integer", "description", "First entry index (1-based)"),
                "index2", Map.of("type", "integer", "description", "Second entry index (1-based)")),
                "required", List.of("index1", "index2")),
            this::compareResponsesInstance));

        tools.put("get_scan_progress", new ToolDef(
            "Get the current scanner status: idle/scanning, issues found, history size",
            Map.of("type", "object", "properties", Map.of()),
            this::getScanProgress));

        tools.put("search_site_map", new ToolDef(
            "Search the site map for URLs matching a pattern",
            Map.of("type", "object", "properties", Map.of(
                "pattern", Map.of("type", "string", "description", "Regex or substring to match against URLs")),
                "required", List.of("pattern")),
            this::searchSiteMap));
    }

    record ToolDef(String description, Map<String, Object> inputSchema, Function<Map<String, Object>, Object> handler) {}

    public void registerTool(String name, String description, Function<Map<String, Object>, Object> handler) {
        tools.put(name, new ToolDef(description, Map.of("type", "object"), handler));
    }

    public int toolCount() { return tools.size(); }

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
            out = new PrintStream(System.out, true, StandardCharsets.UTF_8);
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
            JsonObject req = JsonParser.parseString(json).getAsJsonObject();
            String method = req.has("method") ? req.get("method").getAsString() : "";
            JsonElement idElem = req.get("id");

            switch (method) {
                case "initialize" -> {
                    return jsonRpcResult(idElem, Map.of(
                        "protocolVersion", "2024-11-05",
                        "serverInfo", Map.of("name", "sluice", "version", "0.2.0"),
                        "capabilities", Map.of("tools", Map.of())));
                }
                case "tools/list" -> {
                    var toolList = tools.entrySet().stream()
                        .map(e -> Map.of("name", e.getKey(),
                                "description", e.getValue().description(),
                                "inputSchema", e.getValue().inputSchema()))
                        .toList();
                    return jsonRpcResult(idElem, Map.of("tools", toolList));
                }
                case "tools/call" -> {
                    JsonObject params = req.has("params") ? req.getAsJsonObject("params") : new JsonObject();
                    String toolName = params.has("name") ? params.get("name").getAsString() : "";
                    var def = tools.get(toolName);
                    if (def == null) {
                        return jsonRpcError(idElem, -32601, "Unknown tool: " + toolName);
                    }
                    Map<String, Object> args = extractArguments(params);
                    // Extract progressToken if present for streaming progress
                    if (params.has("_meta") && params.getAsJsonObject("_meta").has("progressToken")) {
                        args.put("_progressToken", params.getAsJsonObject("_meta").get("progressToken").getAsString());
                    }
                    Object result = def.handler().apply(args);
                    return jsonRpcResult(idElem, Map.of(
                        "content", List.of(Map.of("type", "text", "text", GSON.toJson(result)))));
                }
                default -> {
                    if (method.startsWith("notifications/")) return "";
                    return jsonRpcError(idElem, -32601, "Method not found");
                }
            }
        } catch (Exception e) {
            return jsonRpcError(null, -32603, e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName());
        }
    }

    // ===== Original tool implementations =====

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
        String progressToken = (String) args.get("_progressToken");
        javax.swing.SwingUtilities.invokeLater(() -> main.scannerPanel().startActiveScan());
        if (progressToken != null) {
            emitProgress(progressToken, 0, 1);
        }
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

    // ===== New tool implementations =====

    private Object searchResponses(Map<String, Object> args) {
        if (main == null || main.proxyPanel() == null) return Map.of("error", "Sluice not initialized");
        String patternStr = (String) args.getOrDefault("pattern", "");
        if (patternStr.isEmpty()) return Map.of("error", "pattern is required");
        int limit = args.containsKey("limit") ? ((Number) args.get("limit")).intValue() : 20;
        Pattern regex;
        try { regex = Pattern.compile(patternStr, Pattern.CASE_INSENSITIVE); }
        catch (Exception e) { return Map.of("error", "Invalid regex: " + e.getMessage()); }

        var entries = main.proxyPanel().entries();
        List<Map<String, Object>> matches = new ArrayList<>();
        for (int i = entries.size() - 1; i >= 0 && matches.size() < limit; i--) {
            var e = entries.get(i);
            if (e.resp() == null) continue;
            String body = new String(e.resp().bodyUnsafe(), StandardCharsets.UTF_8);
            Matcher m = regex.matcher(body);
            if (m.find()) {
                int start = Math.max(0, m.start() - 40);
                int end = Math.min(body.length(), m.end() + 40);
                matches.add(Map.of(
                    "index", i + 1,
                    "url", e.req().target(),
                    "method", e.req().method(),
                    "status", e.resp().status(),
                    "match", m.group(),
                    "context", body.substring(start, end)));
            }
        }
        return Map.of("matches", matches, "count", matches.size(), "total_searched", entries.size());
    }

    private Object getTargetScope(Map<String, Object> args) {
        if (main == null || main.targetPanel() == null) return Map.of("error", "Sluice not initialized");
        var scope = main.targetPanel().currentScope();
        List<Map<String, String>> includes = new ArrayList<>();
        List<Map<String, String>> excludes = new ArrayList<>();
        for (var rule : scope.include()) {
            includes.add(Map.of(
                "scheme", rule.scheme() != null ? rule.scheme() : "Any",
                "host", rule.host().pattern(),
                "port", rule.port() > 0 ? String.valueOf(rule.port()) : "Any",
                "pathPrefix", rule.pathPrefix() != null ? rule.pathPrefix() : "/"));
        }
        for (var rule : scope.exclude()) {
            excludes.add(Map.of(
                "scheme", rule.scheme() != null ? rule.scheme() : "Any",
                "host", rule.host().pattern(),
                "port", rule.port() > 0 ? String.valueOf(rule.port()) : "Any",
                "pathPrefix", rule.pathPrefix() != null ? rule.pathPrefix() : "/"));
        }
        return Map.of("include", includes, "exclude", excludes);
    }

    private Object addToScope(Map<String, Object> args) {
        if (main == null || main.targetPanel() == null) return Map.of("error", "Sluice not initialized");
        String url = (String) args.getOrDefault("url", "");
        if (url.isEmpty()) return Map.of("error", "url is required");
        if (!url.contains("://")) url = "https://" + url;
        String finalUrl = url;
        javax.swing.SwingUtilities.invokeLater(() -> main.targetPanel().addToScope(finalUrl));
        return Map.of("status", "ok", "message", "Added to scope: " + url);
    }

    private Object crawlTarget(Map<String, Object> args) {
        if (main == null) return Map.of("error", "Sluice not initialized");
        String url = (String) args.getOrDefault("url", "");
        if (url.isEmpty()) return Map.of("error", "url is required");
        int depth = args.containsKey("depth") ? ((Number) args.get("depth")).intValue() : 2;
        String progressToken = (String) args.get("_progressToken");

        try {
            Crawler crawler = new Crawler(u -> true, depth);
            Crawler.CrawlResult result = crawler.crawl(url);
            if (progressToken != null) {
                emitProgress(progressToken, result.discoveredUrls().size(), result.discoveredUrls().size());
            }
            return Map.of(
                "urls_discovered", result.discoveredUrls().size(),
                "urls", new ArrayList<>(result.discoveredUrls()),
                "errors", result.errors().size() > 0 ? result.errors() : Map.of());
        } catch (Exception e) {
            return Map.of("error", "Crawl failed: " + e.getMessage());
        }
    }

    private Object exportScanReport(Map<String, Object> args) {
        if (main == null || main.scanner() == null) return Map.of("error", "Sluice not initialized");
        var issues = main.scanner().issues();
        if (issues.isEmpty()) return Map.of("error", "No issues to export");
        String format = (String) args.getOrDefault("format", "html");

        try {
            java.nio.file.Path tempFile = java.nio.file.Files.createTempFile("sluice-report-", "." + format);
            if ("xml".equalsIgnoreCase(format)) {
                dev.sluice.app.scanner.ReportGenerator.writeXml(issues, tempFile);
            } else {
                dev.sluice.app.scanner.ReportGenerator.writeHtml(issues, tempFile);
            }
            String content = java.nio.file.Files.readString(tempFile);
            java.nio.file.Files.deleteIfExists(tempFile);
            return Map.of("format", format, "issues_count", issues.size(), "report", content);
        } catch (Exception e) {
            return Map.of("error", "Report generation failed: " + e.getMessage());
        }
    }

    private Object getSessionCookies(Map<String, Object> args) {
        if (main == null || main.cookieJar() == null) return Map.of("error", "Sluice not initialized");
        String domain = (String) args.getOrDefault("domain", "");
        if (domain.isEmpty()) return Map.of("error", "domain is required");
        var cookies = main.cookieJar().allCookies();
        List<Map<String, Object>> result = new ArrayList<>();
        List<String> securityNotes = new ArrayList<>();
        for (var c : cookies) {
            if (!c.domain().contains(domain)) continue;
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("name", c.name());
            entry.put("value", c.value());
            entry.put("domain", c.domain());
            entry.put("path", c.path() != null ? c.path() : "/");
            entry.put("secure", c.secure());
            entry.put("httpOnly", c.httpOnly());
            entry.put("expires", c.expires() != null ? c.expires().toString() : "Session");
            result.add(entry);

            if (!c.secure()) securityNotes.add("Cookie '" + c.name() + "' missing Secure flag");
            if (!c.httpOnly()) securityNotes.add("Cookie '" + c.name() + "' missing HttpOnly flag");
            String lower = c.name().toLowerCase();
            if ((lower.contains("session") || lower.contains("token") || lower.contains("auth"))
                    && c.value().length() < 16)
                securityNotes.add("Cookie '" + c.name() + "' looks like a session token but value is short (" + c.value().length() + " chars)");
        }
        return Map.of("cookies", result, "count", result.size(), "security_notes", securityNotes);
    }

    private Object runMacro(Map<String, Object> args) {
        if (main == null) return Map.of("error", "Sluice not initialized");
        @SuppressWarnings("unchecked")
        List<Object> urlObjs = (List<Object>) args.getOrDefault("urls", List.of());
        if (urlObjs.isEmpty()) return Map.of("error", "urls array is required and must not be empty");
        String progressToken = (String) args.get("_progressToken");

        List<Map<String, Object>> steps = new ArrayList<>();
        Map<String, String> collectedCookies = new LinkedHashMap<>();
        int total = urlObjs.size();
        int done = 0;

        for (Object urlObj : urlObjs) {
            String url = urlObj.toString();
            done++;
            if (progressToken != null) emitProgress(progressToken, done, total);
            try {
                var builder = java.net.http.HttpRequest.newBuilder()
                    .uri(java.net.URI.create(url))
                    .timeout(java.time.Duration.ofSeconds(15))
                    .GET();
                if (!collectedCookies.isEmpty()) {
                    StringBuilder cookieHeader = new StringBuilder();
                    collectedCookies.forEach((k, v) -> {
                        if (cookieHeader.length() > 0) cookieHeader.append("; ");
                        cookieHeader.append(k).append("=").append(v);
                    });
                    builder.header("Cookie", cookieHeader.toString());
                }
                var client = java.net.http.HttpClient.newBuilder()
                    .followRedirects(java.net.http.HttpClient.Redirect.NORMAL)
                    .connectTimeout(java.time.Duration.ofSeconds(10))
                    .build();
                var resp = client.send(builder.build(), java.net.http.HttpResponse.BodyHandlers.ofString());

                resp.headers().allValues("Set-Cookie").forEach(sc -> {
                    int eq = sc.indexOf('=');
                    if (eq > 0) {
                        String name = sc.substring(0, eq);
                        int semi = sc.indexOf(';', eq);
                        String value = semi > 0 ? sc.substring(eq + 1, semi) : sc.substring(eq + 1);
                        collectedCookies.put(name, value);
                    }
                });

                steps.add(Map.of("step", done, "url", url, "status", resp.statusCode(),
                        "length", resp.body().length(), "cookies_collected", collectedCookies.size()));
            } catch (Exception e) {
                steps.add(Map.of("step", done, "url", url, "error", e.getMessage()));
            }
        }
        return Map.of("steps", steps, "total_steps", total,
                "final_cookies", collectedCookies, "final_cookie_count", collectedCookies.size());
    }

    public static Object compareResponses(Map<String, Object> args) {
        // Static helper for testability; delegates to instance when main is available
        int index1 = args.containsKey("index1") ? ((Number) args.get("index1")).intValue() : 0;
        int index2 = args.containsKey("index2") ? ((Number) args.get("index2")).intValue() : 0;
        @SuppressWarnings("unchecked")
        List<ProxyPanel.HistoryEntry> entries = (List<ProxyPanel.HistoryEntry>) args.get("_entries");
        if (entries == null) return Map.of("error", "Sluice not initialized");
        if (index1 < 1 || index1 > entries.size()) return Map.of("error", "index1 out of range");
        if (index2 < 1 || index2 > entries.size()) return Map.of("error", "index2 out of range");

        var e1 = entries.get(index1 - 1);
        var e2 = entries.get(index2 - 1);

        Map<String, Object> diff = new LinkedHashMap<>();
        diff.put("entry1", Map.of("index", index1, "method", e1.req().method(), "url", e1.req().target()));
        diff.put("entry2", Map.of("index", index2, "method", e2.req().method(), "url", e2.req().target()));

        // Status comparison
        int s1 = e1.resp() != null ? e1.resp().status() : 0;
        int s2 = e2.resp() != null ? e2.resp().status() : 0;
        diff.put("status_match", s1 == s2);
        diff.put("status1", s1);
        diff.put("status2", s2);

        // Body length comparison
        int len1 = e1.resp() != null ? e1.resp().bodyUnsafe().length : 0;
        int len2 = e2.resp() != null ? e2.resp().bodyUnsafe().length : 0;
        diff.put("length1", len1);
        diff.put("length2", len2);
        diff.put("length_diff", Math.abs(len1 - len2));

        // Header differences
        List<String> headerDiffs = new ArrayList<>();
        if (e1.resp() != null && e2.resp() != null) {
            Set<String> allHeaders = new LinkedHashSet<>();
            e1.resp().headers().entries().forEach(h -> allHeaders.add(h.name().toLowerCase()));
            e2.resp().headers().entries().forEach(h -> allHeaders.add(h.name().toLowerCase()));
            for (String hdr : allHeaders) {
                String v1 = e1.resp().headers().first(hdr).orElse("");
                String v2 = e2.resp().headers().first(hdr).orElse("");
                if (!v1.equals(v2)) {
                    headerDiffs.add(hdr + ": " + (v1.isEmpty() ? "(absent)" : v1) + " vs " + (v2.isEmpty() ? "(absent)" : v2));
                }
            }
        }
        diff.put("header_differences", headerDiffs);
        diff.put("headers_match", headerDiffs.isEmpty());

        return diff;
    }

    private Object compareResponsesInstance(Map<String, Object> args) {
        if (main == null || main.proxyPanel() == null) return Map.of("error", "Sluice not initialized");
        args.put("_entries", main.proxyPanel().entries());
        return compareResponses(args);
    }

    private Object getScanProgress(Map<String, Object> args) {
        if (main == null || main.scanner() == null) return Map.of("error", "Sluice not initialized");
        int issueCount = main.scanner().issues().size();
        int historySize = main.proxyPanel() != null ? main.proxyPanel().entries().size() : 0;
        return Map.of(
            "issues_found", issueCount,
            "history_entries", historySize,
            "scanner_checks_passive", 14,
            "scanner_checks_active", 15);
    }

    private Object searchSiteMap(Map<String, Object> args) {
        if (main == null || main.proxyPanel() == null) return Map.of("error", "Sluice not initialized");
        String patternStr = (String) args.getOrDefault("pattern", "");
        if (patternStr.isEmpty()) return Map.of("error", "pattern is required");

        var entries = main.proxyPanel().entries();
        Set<String> allUrls = new LinkedHashSet<>();
        for (var e : entries) {
            String host = e.req().headers().first("Host").orElse("");
            String scheme = e.meta().tls().isPresent() ? "https" : "http";
            allUrls.add(scheme + "://" + host + e.req().target().split("\\?")[0]);
        }

        Pattern regex;
        try { regex = Pattern.compile(patternStr, Pattern.CASE_INSENSITIVE); }
        catch (Exception e) {
            // Fall back to substring match
            List<String> matches = allUrls.stream().filter(u -> u.toLowerCase().contains(patternStr.toLowerCase())).toList();
            return Map.of("matches", matches, "count", matches.size());
        }

        Pattern finalRegex = regex;
        List<String> matches = allUrls.stream().filter(u -> finalRegex.matcher(u).find()).toList();
        return Map.of("matches", matches, "count", matches.size());
    }

    // ===== Progress streaming =====

    void emitProgress(String progressToken, int progress, int total) {
        if (out == null) return;
        JsonObject notification = new JsonObject();
        notification.addProperty("jsonrpc", "2.0");
        notification.addProperty("method", "notifications/progress");
        JsonObject params = new JsonObject();
        params.addProperty("progressToken", progressToken);
        params.addProperty("progress", progress);
        params.addProperty("total", total);
        notification.add("params", params);
        out.println(GSON.toJson(notification));
    }

    // ===== JSON-RPC helpers =====

    public static Map<String, Object> extractArguments(JsonObject params) {
        Map<String, Object> args = new LinkedHashMap<>();
        if (!params.has("arguments")) return args;
        JsonObject argsObj = params.getAsJsonObject("arguments");
        for (var entry : argsObj.entrySet()) {
            args.put(entry.getKey(), toJavaObject(entry.getValue()));
        }
        return args;
    }

    private static Object toJavaObject(JsonElement elem) {
        if (elem == null || elem.isJsonNull()) return null;
        if (elem.isJsonPrimitive()) {
            JsonPrimitive p = elem.getAsJsonPrimitive();
            if (p.isBoolean()) return p.getAsBoolean();
            if (p.isNumber()) {
                double d = p.getAsDouble();
                if (d == Math.floor(d) && !Double.isInfinite(d)) return (int) d;
                return d;
            }
            return p.getAsString();
        }
        if (elem.isJsonArray()) {
            List<Object> list = new ArrayList<>();
            for (JsonElement e : elem.getAsJsonArray()) list.add(toJavaObject(e));
            return list;
        }
        if (elem.isJsonObject()) {
            Map<String, Object> map = new LinkedHashMap<>();
            for (var e : elem.getAsJsonObject().entrySet()) map.put(e.getKey(), toJavaObject(e.getValue()));
            return map;
        }
        return elem.toString();
    }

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

    static String jsonRpcResult(JsonElement id, Object result) {
        JsonObject resp = new JsonObject();
        resp.addProperty("jsonrpc", "2.0");
        resp.add("id", id != null ? id : com.google.gson.JsonNull.INSTANCE);
        resp.add("result", GSON.toJsonTree(result));
        return GSON.toJson(resp);
    }

    static String jsonRpcError(JsonElement id, int code, String message) {
        JsonObject error = new JsonObject();
        error.addProperty("code", code);
        error.addProperty("message", message);
        JsonObject resp = new JsonObject();
        resp.addProperty("jsonrpc", "2.0");
        resp.add("id", id != null ? id : com.google.gson.JsonNull.INSTANCE);
        resp.add("error", error);
        return GSON.toJson(resp);
    }
}
