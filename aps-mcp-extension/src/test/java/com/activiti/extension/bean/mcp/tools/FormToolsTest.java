package com.activiti.extension.bean.mcp.tools;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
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

class FormToolsTest {

    static class FakeGateway implements ApsModelGateway {
        String seenName;
        String seenFormJson;
        Long updatedId;

        @Override
        public List<ModelSummary> listModels(ModelKind kind, String nameFilter) {
            return List.of();
        }

        @Override
        public String getModelDefinition(long id, ModelFormat format) {
            return "";
        }

        @Override
        public ModelSummary createFormModel(String name, String description, String formJson) {
            this.seenName = name;
            this.seenFormJson = formJson;
            return new ModelSummary(11L, name, ModelKind.FORM, 1);
        }

        @Override
        public ModelSummary updateFormModel(long id, String formJson, String comment) {
            this.updatedId = id;
            this.seenFormJson = formJson;
            return new ModelSummary(id, "F", ModelKind.FORM, 2);
        }
    }

    private static final String VALID_FORM =
            "{\"fields\":[{\"id\":\"fullName\",\"name\":\"Full name\",\"type\":\"text\",\"required\":true}]}";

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
    void create_form_model_forwards_json() {
        FakeGateway gw = new FakeGateway();

        CallToolResult result =
                invoke(
                        FormTools.specifications(gw),
                        "create_form_model",
                        Map.of("name", "Contact", "formJson", VALID_FORM));

        assertEquals("Contact", gw.seenName);
        assertNotNull(gw.seenFormJson);
        assertTrue(gw.seenFormJson.contains("fullName"), gw.seenFormJson);
        assertTrue(text(result).contains("11"), text(result));
    }

    @Test
    void create_rejects_non_json() {
        FakeGateway gw = new FakeGateway();

        CallToolResult result =
                invoke(
                        FormTools.specifications(gw),
                        "create_form_model",
                        Map.of("name", "X", "formJson", "not json at all"));

        assertTrue(Boolean.TRUE.equals(result.isError()), "non-JSON should error");
        assertTrue(gw.seenFormJson == null, "gateway must not be called");
    }

    @Test
    void create_rejects_unknown_field_type() {
        FakeGateway gw = new FakeGateway();

        CallToolResult result =
                invoke(
                        FormTools.specifications(gw),
                        "create_form_model",
                        Map.of(
                                "name",
                                "X",
                                "formJson",
                                "{\"fields\":[{\"id\":\"f\",\"name\":\"n\",\"type\":\"bogus\"}]}"));

        assertTrue(Boolean.TRUE.equals(result.isError()), "unknown field type should error");
        assertTrue(text(result).contains("bogus"), text(result));
        assertTrue(text(result).contains("text"), "should name supported types: " + text(result));
        assertTrue(gw.seenFormJson == null, "gateway must not be called");
    }

    @Test
    void create_rejects_missing_fields_array() {
        FakeGateway gw = new FakeGateway();

        CallToolResult result =
                invoke(
                        FormTools.specifications(gw),
                        "create_form_model",
                        Map.of("name", "X", "formJson", "{\"title\":\"no fields here\"}"));

        assertTrue(Boolean.TRUE.equals(result.isError()), "missing 'fields' should error");
        assertTrue(gw.seenFormJson == null, "gateway must not be called");
    }

    @Test
    void create_rejects_field_missing_required_keys() {
        FakeGateway gw = new FakeGateway();

        CallToolResult result =
                invoke(
                        FormTools.specifications(gw),
                        "create_form_model",
                        Map.of("name", "X", "formJson", "{\"fields\":[{\"type\":\"text\"}]}"));

        assertTrue(Boolean.TRUE.equals(result.isError()), "field without id/name should error");
        assertTrue(gw.seenFormJson == null, "gateway must not be called");
    }

    @Test
    void create_accepts_nested_container_and_ignores_non_field_type() {
        FakeGateway gw = new FakeGateway();

        // A container field nesting a real field, plus a non-field node that carries an
        // id+type outside any 'fields' array (must NOT be treated as a form field type).
        String form =
                "{\"metadata\":{\"id\":\"m\",\"type\":\"CustomThing\"},"
                        + "\"fields\":[{\"id\":\"c1\",\"name\":\"Section\",\"type\":\"container\","
                        + "\"fields\":{\"1\":[{\"id\":\"fullName\",\"name\":\"Full name\",\"type\":\"text\"}]}}]}";

        CallToolResult result =
                invoke(
                        FormTools.specifications(gw),
                        "create_form_model",
                        Map.of("name", "Nested", "formJson", form));

        assertTrue(
                Boolean.FALSE.equals(result.isError()) || result.isError() == null,
                "valid nested form should pass: " + text(result));
        assertEquals("Nested", gw.seenName);
    }

    @Test
    void update_requires_id() {
        FakeGateway gw = new FakeGateway();

        CallToolResult result =
                invoke(
                        FormTools.specifications(gw),
                        "update_form_model",
                        Map.of("formJson", VALID_FORM));

        assertTrue(Boolean.TRUE.equals(result.isError()), "missing id should error");
    }

    @Test
    void update_forwards_id() {
        FakeGateway gw = new FakeGateway();

        CallToolResult result =
                invoke(
                        FormTools.specifications(gw),
                        "update_form_model",
                        Map.of("id", 5, "formJson", VALID_FORM));

        assertEquals(5L, gw.updatedId);
        assertTrue(text(result).contains("version=2"), text(result));
    }
}
