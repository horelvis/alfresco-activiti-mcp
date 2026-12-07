package com.activiti.extension.bean.mcp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.modelcontextprotocol.server.McpServerFeatures.SyncToolSpecification;
import io.modelcontextprotocol.spec.McpSchema;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import jakarta.servlet.http.HttpServlet;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ApsMcpServerTest {

    @Test
    void builds_server_with_serverInfo_and_streamable_transport() {
        ApsMcpServer server = new ApsMcpServer();

        assertNotNull(server.server(), "sync server should be built");
        assertTrue(
                server.transportServlet() instanceof HttpServlet,
                "transport should be an HttpServlet mountable in APS");
        assertEquals("aps-mcp", server.server().getServerInfo().name());
    }

    @Test
    void exposes_registered_tool() {
        ApsMcpServer server = new ApsMcpServer();

        SyncToolSpecification ping =
                SyncToolSpecification.builder()
                        .tool(
                                McpSchema.Tool.builder()
                                        .name("ping")
                                        .description("health probe")
                                        .inputSchema(Map.of("type", "object"))
                                        .build())
                        .callHandler(
                                (exchange, request) ->
                                        CallToolResult.builder().addTextContent("pong").build())
                        .build();

        server.addTool(ping);

        assertTrue(
                server.server().listTools().stream()
                        .anyMatch(tool -> "ping".equals(tool.name())),
                "registered tool should be listed");
    }
}
