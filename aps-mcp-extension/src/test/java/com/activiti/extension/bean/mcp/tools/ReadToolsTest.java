package com.activiti.extension.bean.mcp.tools;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.activiti.extension.bean.mcp.aps.ApsModelGateway;
import com.activiti.extension.bean.mcp.aps.ModelFormat;
import com.activiti.extension.bean.mcp.aps.ModelKind;
import com.activiti.extension.bean.mcp.aps.ModelSummary;
import io.modelcontextprotocol.server.McpServerFeatures.SyncToolSpecification;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.Content;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ReadToolsTest {

    static class FakeGateway implements ApsModelGateway {
        List<ModelSummary> summaries = List.of();
        String definition = "";
        Long seenId;
        ModelFormat seenFormat;
        ModelKind seenKind;
        String seenNameFilter;

        @Override
        public List<ModelSummary> listModels(ModelKind kind, String nameFilter) {
            this.seenKind = kind;
            this.seenNameFilter = nameFilter;
            return summaries;
        }

        @Override
        public String getModelDefinition(long id, ModelFormat format) {
            this.seenId = id;
            this.seenFormat = format;
            return definition;
        }
    }

    private static String text(CallToolResult result) {
        StringBuilder sb = new StringBuilder();
        for (Content c : result.content()) {
            if (c instanceof TextContent tc) {
                sb.append(tc.text());
            }
        }
        return sb.toString();
    }

    private static CallToolResult invoke(
            List<SyncToolSpecification> specs, String name, Map<String, Object> args) {
        SyncToolSpecification spec =
                specs.stream()
                        .filter(s -> name.equals(s.tool().name()))
                        .findFirst()
                        .orElseThrow(() -> new AssertionError("tool not found: " + name));
        return spec.callHandler().apply(null, new CallToolRequest(name, args));
    }

    @Test
    void list_models_returns_summaries_as_text() {
        FakeGateway gw = new FakeGateway();
        gw.summaries =
                List.of(
                        new ModelSummary(10L, "Onboarding", ModelKind.PROCESS, 3),
                        new ModelSummary(20L, "Expense Form", ModelKind.FORM, 1));

        CallToolResult result = invoke(ReadTools.specifications(gw), "list_models", Map.of());

        String out = text(result);
        assertTrue(out.contains("Onboarding") && out.contains("10"), out);
        assertTrue(out.contains("Expense Form") && out.contains("20"), out);
    }

    @Test
    void get_model_passes_format_through() {
        FakeGateway gw = new FakeGateway();
        gw.definition = "<definitions/>";

        CallToolResult result =
                invoke(
                        ReadTools.specifications(gw),
                        "get_model",
                        Map.of("id", 5, "format", "bpmn"));

        assertEquals(5L, gw.seenId);
        assertEquals(ModelFormat.BPMN, gw.seenFormat);
        assertEquals("<definitions/>", text(result));
    }

    @Test
    void get_model_returns_error_when_gateway_throws() {
        ApsModelGateway throwing =
                new ApsModelGateway() {
                    @Override
                    public List<ModelSummary> listModels(ModelKind kind, String nameFilter) {
                        return List.of();
                    }

                    @Override
                    public String getModelDefinition(long id, ModelFormat format) {
                        throw new IllegalArgumentException("No model with id " + id);
                    }
                };

        CallToolResult result =
                invoke(
                        ReadTools.specifications(throwing),
                        "get_model",
                        Map.of("id", 999, "format", "bpmn"));

        assertTrue(Boolean.TRUE.equals(result.isError()), "gateway failure should be a tool error");
        assertTrue(text(result).contains("999"), text(result));
    }

    @Test
    void list_models_rejects_bad_kind() {
        FakeGateway gw = new FakeGateway();

        CallToolResult result =
                invoke(ReadTools.specifications(gw), "list_models", Map.of("type", "nope"));

        assertTrue(Boolean.TRUE.equals(result.isError()), "bad kind should be an error");
        String out = text(result).toLowerCase();
        assertTrue(out.contains("process") && out.contains("form") && out.contains("app"), out);
    }
}
