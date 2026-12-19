package dev.sluice.app;

import static org.junit.jupiter.api.Assertions.*;
import dev.sluice.app.mcp.McpServer;
import org.junit.jupiter.api.Test;

class McpServerTest {
    @Test void initializeReturnsProtocolVersion() {
        McpServer mcp = new McpServer();
        String resp = mcp.handleRequest("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\",\"params\":{}}");
        assertTrue(resp.contains("\"protocolVersion\""));
        assertTrue(resp.contains("sluice"));
        assertTrue(resp.contains("0.1.1"));
    }

    @Test void toolsListReturnsRegisteredTools() {
        McpServer mcp = new McpServer();
        String resp = mcp.handleRequest("{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"tools/list\",\"params\":{}}");
        assertTrue(resp.contains("get_proxy_history"));
        assertTrue(resp.contains("get_scan_issues"));
        assertTrue(resp.contains("decode"));
        assertTrue(resp.contains("get_cookies"));
        assertTrue(resp.contains("send_to_repeater"));
        assertTrue(resp.contains("start_active_scan"));
        assertTrue(resp.contains("get_intercept_status"));
        assertTrue(resp.contains("inputSchema"));
    }

    @Test void toolCallWithoutMainWindowReturnsError() {
        McpServer mcp = new McpServer();
        String resp = mcp.handleRequest("{\"jsonrpc\":\"2.0\",\"id\":3,\"method\":\"tools/call\",\"params\":{\"name\":\"get_proxy_history\",\"arguments\":{}}}");
        assertTrue(resp.contains("\"result\""));
        assertTrue(resp.contains("not initialized"));
    }

    @Test void unknownToolReturnsError() {
        McpServer mcp = new McpServer();
        String resp = mcp.handleRequest("{\"jsonrpc\":\"2.0\",\"id\":4,\"method\":\"tools/call\",\"params\":{\"name\":\"nonexistent\"}}");
        assertTrue(resp.contains("\"error\""));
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
        var args = McpServer.extractArguments("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/call\",\"params\":{\"name\":\"get_request_detail\",\"arguments\":{\"index\":42}}}");
        assertEquals(42, args.get("index"));
    }

    @Test void argumentParsingWorksForStrings() {
        var args = McpServer.extractArguments("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/call\",\"params\":{\"name\":\"get_proxy_history\",\"arguments\":{\"filter\":\"login\",\"limit\":10}}}");
        assertEquals("login", args.get("filter"));
        assertEquals(10, args.get("limit"));
    }

    @Test void notificationsReturnEmpty() {
        McpServer mcp = new McpServer();
        String resp = mcp.handleRequest("{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"}");
        assertEquals("", resp);
    }
}
