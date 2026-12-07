package com.activiti.extension.bean.mcp.aps;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.activiti.extension.testsupport.McpHttpClient;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/**
 * Drives the live MCP endpoint over HTTP against a running APS stack. Enabled only when {@code
 * APS_IT=1}. Verifies the read tools end to end (transport + controller + adapter + APS services).
 */
@EnabledIfEnvironmentVariable(named = "APS_IT", matches = "1")
class ApsModelGatewayImplIT {

    private static McpHttpClient client;

    @BeforeAll
    static void setUp() throws Exception {
        client = McpHttpClient.connect();
    }

    @Test
    void list_models_returns_without_error() throws Exception {
        McpHttpClient.ToolResult result = client.callTool("list_models", "{}");

        assertFalse(result.isError(), "list_models should not error: " + result.text());
        assertNotNull(result.text());
    }

    @Test
    void tools_are_advertised() throws Exception {
        var toolNames = client.listToolNames();

        assertTrue(toolNames.contains("list_models"), toolNames.toString());
        assertTrue(toolNames.contains("get_model"), toolNames.toString());
    }

    @Test
    void get_model_rejects_unknown_format() throws Exception {
        McpHttpClient.ToolResult result = client.callTool("get_model", "{\"id\":1,\"format\":\"nope\"}");

        assertTrue(result.isError(), "unknown format should be an error");
        assertTrue(result.text().toLowerCase().contains("format"), result.text());
    }

    @Test
    void get_model_on_seeded_process_returns_bpmn() throws Exception {
        Long seededId = client.firstModelId("process");
        org.junit.jupiter.api.Assumptions.assumeTrue(
                seededId != null, "no process model seeded in APS; skipping content assertion");

        McpHttpClient.ToolResult result =
                client.callTool(
                        "get_model",
                        "{\"id\":" + seededId + ",\"format\":\"bpmn\"}");

        assertFalse(result.isError(), result.text());
        assertTrue(result.text().contains("definitions"), "expected BPMN XML: " + result.text());
    }

    @Test
    void unauthorized_request_is_rejected() throws Exception {
        int status = McpHttpClient.initializeStatusWithToken("bogus.token.value");
        assertEquals(401, status, "bogus bearer must be rejected");
    }
}
