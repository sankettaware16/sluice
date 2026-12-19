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
    }

    @Test void toolsListReturnsRegisteredTools() {
        McpServer mcp = new McpServer();
        String resp = mcp.handleRequest("{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"tools/list\",\"params\":{}}");
        assertTrue(resp.contains("get_proxy_history"));
        assertTrue(resp.contains("send_request"));
        assertTrue(resp.contains("get_scan_issues"));
    }

    @Test void toolCallReturnsResult() {
        McpServer mcp = new McpServer();
        String resp = mcp.handleRequest("{\"jsonrpc\":\"2.0\",\"id\":3,\"method\":\"tools/call\",\"params\":{\"name\":\"get_proxy_history\"}}");
        assertTrue(resp.contains("\"result\""));
        assertFalse(resp.contains("\"error\""));
    }

    @Test void unknownToolReturnsError() {
        McpServer mcp = new McpServer();
        String resp = mcp.handleRequest("{\"jsonrpc\":\"2.0\",\"id\":4,\"method\":\"tools/call\",\"params\":{\"name\":\"nonexistent\"}}");
        assertTrue(resp.contains("\"error\""));
    }
}
