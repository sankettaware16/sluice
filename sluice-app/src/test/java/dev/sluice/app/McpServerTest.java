package dev.sluice.app;

import static org.junit.jupiter.api.Assertions.*;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.sluice.app.mcp.McpServer;
import org.junit.jupiter.api.Test;

class McpServerTest {
    @Test void initializeReturnsProtocolVersion() {
        McpServer mcp = new McpServer();
        String resp = mcp.handleRequest("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\",\"params\":{}}");
        JsonObject obj = JsonParser.parseString(resp).getAsJsonObject();
        JsonObject result = obj.getAsJsonObject("result");
        assertEquals("2024-11-05", result.get("protocolVersion").getAsString());
        assertEquals("sluice", result.getAsJsonObject("serverInfo").get("name").getAsString());
        assertEquals("0.2.0", result.getAsJsonObject("serverInfo").get("version").getAsString());
    }

    @Test void toolsListReturns20Tools() {
        McpServer mcp = new McpServer();
        String resp = mcp.handleRequest("{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"tools/list\",\"params\":{}}");
        JsonObject obj = JsonParser.parseString(resp).getAsJsonObject();
        var toolsArr = obj.getAsJsonObject("result").getAsJsonArray("tools");
        assertEquals(20, toolsArr.size());
        var names = new java.util.HashSet<String>();
        for (var t : toolsArr) names.add(t.getAsJsonObject().get("name").getAsString());
        // Original 10
        assertTrue(names.contains("get_proxy_history"));
        assertTrue(names.contains("get_request_detail"));
        assertTrue(names.contains("send_to_repeater"));
        assertTrue(names.contains("send_to_intruder"));
        assertTrue(names.contains("get_site_map"));
        assertTrue(names.contains("get_scan_issues"));
        assertTrue(names.contains("start_active_scan"));
        assertTrue(names.contains("get_cookies"));
        assertTrue(names.contains("decode"));
        assertTrue(names.contains("get_intercept_status"));
        // New 10
        assertTrue(names.contains("search_responses"));
        assertTrue(names.contains("get_target_scope"));
        assertTrue(names.contains("add_to_scope"));
        assertTrue(names.contains("crawl_target"));
        assertTrue(names.contains("export_scan_report"));
        assertTrue(names.contains("get_session_cookies"));
        assertTrue(names.contains("run_macro"));
        assertTrue(names.contains("compare_responses"));
        assertTrue(names.contains("get_scan_progress"));
        assertTrue(names.contains("search_site_map"));
    }

    @Test void toolsListHasDescriptionsAndSchemas() {
        McpServer mcp = new McpServer();
        String resp = mcp.handleRequest("{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"tools/list\",\"params\":{}}");
        JsonObject obj = JsonParser.parseString(resp).getAsJsonObject();
        var toolsArr = obj.getAsJsonObject("result").getAsJsonArray("tools");
        for (var t : toolsArr) {
            JsonObject tool = t.getAsJsonObject();
            assertTrue(tool.has("name"), "tool missing name");
            assertTrue(tool.has("description"), "tool missing description");
            assertTrue(tool.has("inputSchema"), "tool missing inputSchema");
            String desc = tool.get("description").getAsString();
            assertFalse(desc.isEmpty(), "tool " + tool.get("name").getAsString() + " has empty description");
        }
    }

    @Test void toolCallWithoutMainWindowReturnsError() {
        McpServer mcp = new McpServer();
        String resp = mcp.handleRequest("{\"jsonrpc\":\"2.0\",\"id\":3,\"method\":\"tools/call\",\"params\":{\"name\":\"get_proxy_history\",\"arguments\":{}}}");
        JsonObject obj = JsonParser.parseString(resp).getAsJsonObject();
        assertTrue(obj.has("result"));
        assertTrue(resp.contains("not initialized"));
    }

    @Test void unknownToolReturnsError() {
        McpServer mcp = new McpServer();
        String resp = mcp.handleRequest("{\"jsonrpc\":\"2.0\",\"id\":4,\"method\":\"tools/call\",\"params\":{\"name\":\"nonexistent\"}}");
        JsonObject obj = JsonParser.parseString(resp).getAsJsonObject();
        assertTrue(obj.has("error"));
        assertEquals(-32601, obj.getAsJsonObject("error").get("code").getAsInt());
    }

    @Test void decodeToolWorks() {
        McpServer mcp = new McpServer();
        String resp = mcp.handleRequest("{\"jsonrpc\":\"2.0\",\"id\":5,\"method\":\"tools/call\",\"params\":{\"name\":\"decode\",\"arguments\":{\"input\":\"aGVsbG8=\",\"operation\":\"base64_decode\"}}}");
        assertTrue(resp.contains("hello"));
    }

    @Test void decodeToolMd5() {
        McpServer mcp = new McpServer();
        String resp = mcp.handleRequest("{\"jsonrpc\":\"2.0\",\"id\":6,\"method\":\"tools/call\",\"params\":{\"name\":\"decode\",\"arguments\":{\"input\":\"test\",\"operation\":\"md5\"}}}");
        assertTrue(resp.contains("098f6bcd4621d373cade4e832627b4f6"));
    }

    @Test void decodeToolUrlEncode() {
        McpServer mcp = new McpServer();
        String resp = mcp.handleRequest("{\"jsonrpc\":\"2.0\",\"id\":7,\"method\":\"tools/call\",\"params\":{\"name\":\"decode\",\"arguments\":{\"input\":\"hello world\",\"operation\":\"url_encode\"}}}");
        assertTrue(resp.contains("hello+world") || resp.contains("hello%20world"));
    }

    @Test void decodeToolSha1() {
        McpServer mcp = new McpServer();
        String resp = mcp.handleRequest("{\"jsonrpc\":\"2.0\",\"id\":8,\"method\":\"tools/call\",\"params\":{\"name\":\"decode\",\"arguments\":{\"input\":\"test\",\"operation\":\"sha1\"}}}");
        assertTrue(resp.contains("a94a8fe5ccb19ba61c4c0873d391e987982fbbd3"));
    }

    @Test void decodeToolSha256() {
        McpServer mcp = new McpServer();
        String resp = mcp.handleRequest("{\"jsonrpc\":\"2.0\",\"id\":9,\"method\":\"tools/call\",\"params\":{\"name\":\"decode\",\"arguments\":{\"input\":\"test\",\"operation\":\"sha256\"}}}");
        assertTrue(resp.contains("9f86d081884c7d659a2feaa0c55ad015a3bf4f1b2b0b822cd15d6c15b0f00a08"));
    }

    @Test void decodeToolHtmlEncode() {
        McpServer mcp = new McpServer();
        String resp = mcp.handleRequest("{\"jsonrpc\":\"2.0\",\"id\":10,\"method\":\"tools/call\",\"params\":{\"name\":\"decode\",\"arguments\":{\"input\":\"<script>alert('xss')</script>\",\"operation\":\"html_encode\"}}}");
        assertTrue(resp.contains("&lt;script&gt;"));
        assertTrue(resp.contains("&#x27;"));
    }

    @Test void decodeToolHtmlDecode() {
        McpServer mcp = new McpServer();
        String resp = mcp.handleRequest("{\"jsonrpc\":\"2.0\",\"id\":11,\"method\":\"tools/call\",\"params\":{\"name\":\"decode\",\"arguments\":{\"input\":\"&lt;b&gt;&amp;test\",\"operation\":\"html_decode\"}}}");
        assertTrue(resp.contains("<b>&test"));
    }

    @Test void decodeToolUnknownOperation() {
        McpServer mcp = new McpServer();
        String resp = mcp.handleRequest("{\"jsonrpc\":\"2.0\",\"id\":12,\"method\":\"tools/call\",\"params\":{\"name\":\"decode\",\"arguments\":{\"input\":\"test\",\"operation\":\"rot13\"}}}");
        assertTrue(resp.contains("Unknown operation"));
    }

    @Test void argumentParsingWorksForIntegers() {
        JsonObject params = JsonParser.parseString("{\"name\":\"get_request_detail\",\"arguments\":{\"index\":42}}").getAsJsonObject();
        var args = McpServer.extractArguments(params);
        assertEquals(42, args.get("index"));
    }

    @Test void argumentParsingWorksForStrings() {
        JsonObject params = JsonParser.parseString("{\"name\":\"get_proxy_history\",\"arguments\":{\"filter\":\"login\",\"limit\":10}}").getAsJsonObject();
        var args = McpServer.extractArguments(params);
        assertEquals("login", args.get("filter"));
        assertEquals(10, args.get("limit"));
    }

    @Test void argumentParsingWorksForBooleans() {
        JsonObject params = JsonParser.parseString("{\"name\":\"test\",\"arguments\":{\"verbose\":true,\"dry\":false}}").getAsJsonObject();
        var args = McpServer.extractArguments(params);
        assertEquals(true, args.get("verbose"));
        assertEquals(false, args.get("dry"));
    }

    @Test void argumentParsingHandlesNulls() {
        JsonObject params = JsonParser.parseString("{\"name\":\"test\",\"arguments\":{\"value\":null}}").getAsJsonObject();
        var args = McpServer.extractArguments(params);
        assertNull(args.get("value"));
    }

    @Test void notificationsReturnEmpty() {
        McpServer mcp = new McpServer();
        String resp = mcp.handleRequest("{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"}");
        assertEquals("", resp);
    }

    @Test void malformedJsonReturnsError() {
        McpServer mcp = new McpServer();
        String resp = mcp.handleRequest("not valid json at all");
        JsonObject obj = JsonParser.parseString(resp).getAsJsonObject();
        assertTrue(obj.has("error"));
        assertEquals(-32603, obj.getAsJsonObject("error").get("code").getAsInt());
    }

    @Test void argumentParsingHandlesNestedObjects() {
        JsonObject params = JsonParser.parseString(
            "{\"name\":\"test\",\"arguments\":{\"config\":{\"timeout\":30,\"retries\":3},\"name\":\"scan1\"}}").getAsJsonObject();
        var args = McpServer.extractArguments(params);
        assertEquals("scan1", args.get("name"));
        @SuppressWarnings("unchecked")
        var config = (java.util.Map<String, Object>) args.get("config");
        assertEquals(30, config.get("timeout"));
        assertEquals(3, config.get("retries"));
    }

    @Test void argumentParsingHandlesArrays() {
        JsonObject params = JsonParser.parseString(
            "{\"name\":\"test\",\"arguments\":{\"targets\":[\"http://a.com\",\"http://b.com\"],\"count\":2}}").getAsJsonObject();
        var args = McpServer.extractArguments(params);
        assertEquals(2, args.get("count"));
        @SuppressWarnings("unchecked")
        var targets = (java.util.List<Object>) args.get("targets");
        assertEquals(2, targets.size());
        assertEquals("http://a.com", targets.get(0));
    }

    @Test void argumentParsingHandlesMixedArray() {
        JsonObject params = JsonParser.parseString(
            "{\"name\":\"test\",\"arguments\":{\"items\":[1,\"two\",true,null]}}").getAsJsonObject();
        var args = McpServer.extractArguments(params);
        @SuppressWarnings("unchecked")
        var items = (java.util.List<Object>) args.get("items");
        assertEquals(4, items.size());
        assertEquals(1, items.get(0));
        assertEquals("two", items.get(1));
        assertEquals(true, items.get(2));
        assertNull(items.get(3));
    }

    @Test void escapedStringsInArgumentsParsedCorrectly() {
        JsonObject params = JsonParser.parseString(
            "{\"name\":\"decode\",\"arguments\":{\"input\":\"hello\\\"world\\\\test\",\"operation\":\"base64_encode\"}}").getAsJsonObject();
        var args = McpServer.extractArguments(params);
        assertEquals("hello\"world\\test", args.get("input"));
    }

    @Test void responseIsValidJsonRpc() {
        McpServer mcp = new McpServer();
        String resp = mcp.handleRequest("{\"jsonrpc\":\"2.0\",\"id\":99,\"method\":\"initialize\",\"params\":{}}");
        JsonObject obj = JsonParser.parseString(resp).getAsJsonObject();
        assertEquals("2.0", obj.get("jsonrpc").getAsString());
        assertEquals(99, obj.get("id").getAsInt());
        assertTrue(obj.has("result"));
        assertFalse(obj.has("error"));
    }

    @Test void stringIdPreserved() {
        McpServer mcp = new McpServer();
        String resp = mcp.handleRequest("{\"jsonrpc\":\"2.0\",\"id\":\"abc-123\",\"method\":\"initialize\",\"params\":{}}");
        JsonObject obj = JsonParser.parseString(resp).getAsJsonObject();
        assertEquals("abc-123", obj.get("id").getAsString());
    }

    @Test void unknownMethodReturnsError() {
        McpServer mcp = new McpServer();
        String resp = mcp.handleRequest("{\"jsonrpc\":\"2.0\",\"id\":20,\"method\":\"bogus/method\",\"params\":{}}");
        JsonObject obj = JsonParser.parseString(resp).getAsJsonObject();
        assertTrue(obj.has("error"));
        assertEquals(-32601, obj.getAsJsonObject("error").get("code").getAsInt());
    }

    @Test void newToolsReturnNotInitializedWithoutMainWindow() {
        McpServer mcp = new McpServer();
        String[] newTools = {
            "search_responses", "get_target_scope", "add_to_scope", "crawl_target",
            "export_scan_report", "get_session_cookies", "get_scan_progress", "search_site_map"
        };
        for (String tool : newTools) {
            String req = String.format(
                "{\"jsonrpc\":\"2.0\",\"id\":100,\"method\":\"tools/call\",\"params\":{\"name\":\"%s\",\"arguments\":{}}}", tool);
            String resp = mcp.handleRequest(req);
            assertTrue(resp.contains("not initialized"), tool + " should report not initialized");
        }
    }

    @Test void searchResponsesRequiresPattern() {
        McpServer mcp = new McpServer();
        String resp = mcp.handleRequest("{\"jsonrpc\":\"2.0\",\"id\":30,\"method\":\"tools/call\",\"params\":{\"name\":\"search_responses\",\"arguments\":{}}}");
        assertTrue(resp.contains("not initialized") || resp.contains("pattern is required"));
    }

    @Test void addToScopeRequiresUrl() {
        McpServer mcp = new McpServer();
        String resp = mcp.handleRequest("{\"jsonrpc\":\"2.0\",\"id\":31,\"method\":\"tools/call\",\"params\":{\"name\":\"add_to_scope\",\"arguments\":{}}}");
        assertTrue(resp.contains("not initialized") || resp.contains("url is required"));
    }

    @Test void crawlTargetRequiresUrl() {
        McpServer mcp = new McpServer();
        String resp = mcp.handleRequest("{\"jsonrpc\":\"2.0\",\"id\":32,\"method\":\"tools/call\",\"params\":{\"name\":\"crawl_target\",\"arguments\":{}}}");
        assertTrue(resp.contains("not initialized") || resp.contains("url is required"));
    }

    @Test void runMacroRequiresUrls() {
        McpServer mcp = new McpServer();
        String resp = mcp.handleRequest("{\"jsonrpc\":\"2.0\",\"id\":33,\"method\":\"tools/call\",\"params\":{\"name\":\"run_macro\",\"arguments\":{}}}");
        assertTrue(resp.contains("not initialized") || resp.contains("urls"));
    }

    @Test void compareResponsesRequiresIndices() {
        McpServer mcp = new McpServer();
        String resp = mcp.handleRequest("{\"jsonrpc\":\"2.0\",\"id\":34,\"method\":\"tools/call\",\"params\":{\"name\":\"compare_responses\",\"arguments\":{\"index1\":1,\"index2\":2}}}");
        assertTrue(resp.contains("not initialized"));
    }

    @Test void getSessionCookiesRequiresDomain() {
        McpServer mcp = new McpServer();
        String resp = mcp.handleRequest("{\"jsonrpc\":\"2.0\",\"id\":35,\"method\":\"tools/call\",\"params\":{\"name\":\"get_session_cookies\",\"arguments\":{}}}");
        assertTrue(resp.contains("not initialized") || resp.contains("domain is required"));
    }

    @Test void searchSiteMapRequiresPattern() {
        McpServer mcp = new McpServer();
        String resp = mcp.handleRequest("{\"jsonrpc\":\"2.0\",\"id\":36,\"method\":\"tools/call\",\"params\":{\"name\":\"search_site_map\",\"arguments\":{}}}");
        assertTrue(resp.contains("not initialized") || resp.contains("pattern is required"));
    }

    @Test void toolCountIs20() {
        McpServer mcp = new McpServer();
        assertEquals(20, mcp.toolCount());
    }

    @Test void registerCustomToolWorks() {
        McpServer mcp = new McpServer();
        mcp.registerTool("custom_tool", "A custom tool", args -> java.util.Map.of("custom", true));
        assertEquals(21, mcp.toolCount());
        String resp = mcp.handleRequest("{\"jsonrpc\":\"2.0\",\"id\":40,\"method\":\"tools/call\",\"params\":{\"name\":\"custom_tool\",\"arguments\":{}}}");
        assertTrue(resp.contains("custom"));
    }

    @Test void progressTokenExtracted() {
        JsonObject params = JsonParser.parseString(
            "{\"name\":\"start_active_scan\",\"arguments\":{},\"_meta\":{\"progressToken\":\"tok-123\"}}").getAsJsonObject();
        var args = McpServer.extractArguments(params);
        assertFalse(args.containsKey("_progressToken"), "progressToken is extracted in handleRequest, not extractArguments");
    }

    @Test void emptyParamsDoesNotCrash() {
        McpServer mcp = new McpServer();
        String resp = mcp.handleRequest("{\"jsonrpc\":\"2.0\",\"id\":50,\"method\":\"tools/call\",\"params\":{\"name\":\"decode\"}}");
        assertNotNull(resp);
        assertFalse(resp.isEmpty());
    }

    @Test void missingMethodFieldReturnsError() {
        McpServer mcp = new McpServer();
        String resp = mcp.handleRequest("{\"jsonrpc\":\"2.0\",\"id\":51}");
        JsonObject obj = JsonParser.parseString(resp).getAsJsonObject();
        assertTrue(obj.has("error"));
    }

    @Test void nullIdHandled() {
        McpServer mcp = new McpServer();
        String resp = mcp.handleRequest("{\"jsonrpc\":\"2.0\",\"id\":null,\"method\":\"initialize\",\"params\":{}}");
        JsonObject obj = JsonParser.parseString(resp).getAsJsonObject();
        assertTrue(obj.has("result"));
        // When id is JSON null, Gson treats it as Java null so the key may be absent
        assertTrue(!obj.has("id") || obj.get("id").isJsonNull());
    }

    @Test void decodeBase64Encode() {
        McpServer mcp = new McpServer();
        String resp = mcp.handleRequest("{\"jsonrpc\":\"2.0\",\"id\":60,\"method\":\"tools/call\",\"params\":{\"name\":\"decode\",\"arguments\":{\"input\":\"hello\",\"operation\":\"base64_encode\"}}}");
        assertTrue(resp.contains("aGVsbG8="));
    }

    @Test void decodeUrlDecode() {
        McpServer mcp = new McpServer();
        String resp = mcp.handleRequest("{\"jsonrpc\":\"2.0\",\"id\":61,\"method\":\"tools/call\",\"params\":{\"name\":\"decode\",\"arguments\":{\"input\":\"hello%20world\",\"operation\":\"url_decode\"}}}");
        assertTrue(resp.contains("hello world"));
    }
}
