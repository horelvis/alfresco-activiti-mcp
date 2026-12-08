package com.activiti.extension.bean.mcp.tools;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.activiti.extension.bean.mcp.aps.ApsModelGateway;
import com.activiti.extension.bean.mcp.aps.ModelFormat;
import com.activiti.extension.bean.mcp.aps.ModelKind;
import com.activiti.extension.bean.mcp.aps.ModelSummary;
import com.activiti.extension.bean.mcp.aps.PublishResult;
import io.modelcontextprotocol.server.McpServerFeatures.SyncToolSpecification;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.Content;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AppToolsTest {

    static class FakeGateway implements ApsModelGateway {
        List<Long> createdProcessIds;
        List<Long> updatedProcessIds;
        Long publishedId;
        Boolean publishedDeployToUser;
        RuntimeException publishError;

        @Override
        public List<ModelSummary> listModels(ModelKind kind, String nameFilter) {
            return List.of();
        }

        @Override
        public String getModelDefinition(long id, ModelFormat format) {
            return "";
        }

        @Override
        public ModelSummary createAppDefinition(
                String name,
                String description,
                String icon,
                String theme,
                List<Long> processModelIds) {
            this.createdProcessIds = processModelIds;
            return new ModelSummary(20L, name, ModelKind.APP, 1);
        }

        @Override
        public ModelSummary updateAppDefinition(
                long id, String name, String description, List<Long> processModelIds) {
            this.updatedProcessIds = processModelIds;
            return new ModelSummary(id, "App", ModelKind.APP, 2);
        }

        @Override
        public PublishResult publishAppDefinition(long id, String comment, boolean deployToUser) {
            if (publishError != null) {
                throw publishError;
            }
            this.publishedId = id;
            this.publishedDeployToUser = deployToUser;
            return new PublishResult(id, deployToUser, "published");
        }
    }

    private static String text(CallToolResult r) {
        StringBuilder sb = new StringBuilder();
        for (Content c : r.content()) {
            if (c instanceof TextContent tc) {
                sb.append(tc.text());
            }
        }
        return sb.toString();
    }

    private static CallToolResult invoke(
            List<SyncToolSpecification> specs, String name, Map<String, Object> args) {
        return specs.stream()
                .filter(s -> name.equals(s.tool().name()))
                .findFirst()
                .orElseThrow()
                .callHandler()
                .apply(null, new CallToolRequest(name, args));
    }

    @Test
    void create_app_forwards_process_ids() {
        FakeGateway gw = new FakeGateway();

        CallToolResult result =
                invoke(
                        AppTools.specifications(gw),
                        "create_app_definition",
                        Map.of("name", "My App", "processModelIds", List.of(1, 2)));

        assertEquals(List.of(1L, 2L), gw.createdProcessIds);
        assertTrue(text(result).contains("20"), text(result));
    }

    @Test
    void publish_defaults_deployToUser_true() {
        FakeGateway gw = new FakeGateway();

        CallToolResult result =
                invoke(
                        AppTools.specifications(gw),
                        "publish_app_definition",
                        Map.of("id", 20));

        assertEquals(20L, gw.publishedId);
        assertEquals(Boolean.TRUE, gw.publishedDeployToUser);
        assertTrue(Boolean.FALSE.equals(result.isError()) || result.isError() == null, text(result));
    }

    @Test
    void publish_reports_error_for_unknown_process() {
        FakeGateway gw = new FakeGateway();
        gw.publishError = new IllegalStateException("Unknown process model 999");

        CallToolResult result =
                invoke(AppTools.specifications(gw), "publish_app_definition", Map.of("id", 20));

        assertTrue(Boolean.TRUE.equals(result.isError()), "publish failure should error");
        assertTrue(text(result).contains("Unknown process model 999"), text(result));
    }

    @Test
    void update_app_changes_process_list() {
        FakeGateway gw = new FakeGateway();

        CallToolResult result =
                invoke(
                        AppTools.specifications(gw),
                        "update_app_definition",
                        Map.of("id", 20, "processModelIds", List.of(3, 4, 5)));

        assertEquals(List.of(3L, 4L, 5L), gw.updatedProcessIds);
        assertTrue(text(result).contains("version=2"), text(result));
    }
}
