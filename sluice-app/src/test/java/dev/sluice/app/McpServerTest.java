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
        assertEquals("0.1.1", result.getAsJsonObject("serverInfo").get("version").getAsString());
    }

    @Test void toolsListReturnsRegisteredTools() {
        McpServer mcp = new McpServer();
        String resp = mcp.handleRequest("{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"tools/list\",\"params\":{}}");
        JsonObject obj = JsonParser.parseString(resp).getAsJsonObject();
        var toolsArr = obj.getAsJsonObject("result").getAsJsonArray("tools");
        assertTrue(toolsArr.size() >= 10);
        var names = new java.util.HashSet<String>();
        for (var t : toolsArr) names.add(t.getAsJsonObject().get("name").getAsString());
        assertTrue(names.contains("get_proxy_history"));
        assertTrue(names.contains("get_scan_issues"));
        assertTrue(names.contains("decode"));
        assertTrue(names.contains("get_cookies"));
        assertTrue(names.contains("send_to_repeater"));
        assertTrue(names.contains("start_active_scan"));
        assertTrue(names.contains("get_intercept_status"));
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
}
