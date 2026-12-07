package com.activiti.extension.bean.mcp.tools;

import com.activiti.extension.bean.mcp.aps.ApsModelGateway;
import com.activiti.extension.bean.mcp.aps.ApsSecurityContext;
import com.activiti.extension.bean.mcp.aps.ModelSummary;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.modelcontextprotocol.server.McpServerFeatures.SyncToolSpecification;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.Tool;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/** MCP tools that create and version APS forms from form-definition JSON. */
public final class FormTools {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** Supported field {@code type} values, verbatim from APS {@code FormFieldTypes} (25.2.3). */
    static final Set<String> SUPPORTED_TYPES =
            Set.of(
                    "text",
                    "multi-line-text",
                    "integer",
                    "amount",
                    "date",
                    "datetime",
                    "boolean",
                    "radio-buttons",
                    "dropdown",
                    "typeahead",
                    "upload",
                    "select-folder",
                    "document",
                    "group",
                    "readonly",
                    "readonly-text",
                    "people",
                    "functional-group",
                    "dynamic-table",
                    "hyperlink",
                    "container");

    private FormTools() {}

    public static List<SyncToolSpecification> specifications(ApsModelGateway gateway) {
        return List.of(createFormModel(gateway), updateFormModel(gateway));
    }

    private static SyncToolSpecification createFormModel(ApsModelGateway gateway) {
        Tool tool =
                Tool.builder()
                        .name("create_form_model")
                        .description(
                                "Create an APS form from a form-definition JSON object (a 'fields'"
                                        + " array). See the form-and-task-reference resource for the"
                                        + " supported field types and how a user task links to a"
                                        + " form.")
                        .inputSchema(
                                Map.of(
                                        "type", "object",
                                        "required", List.of("name", "formJson"),
                                        "properties",
                                                Map.of(
                                                        "name", Map.of("type", "string"),
                                                        "description", Map.of("type", "string"),
                                                        "formJson", Map.of("type", "string"))))
                        .build();
        return SyncToolSpecification.builder()
                .tool(tool)
                .callHandler(
                        (exchange, request) -> {
                            Map<String, Object> args = request.arguments();
                            String name = str(args.get("name"));
                            if (name == null || name.isBlank()) {
                                return error("'name' is required.");
                            }
                            String formJson = str(args.get("formJson"));
                            String description = str(args.get("description"));
                            String validationError = validate(formJson);
                            if (validationError != null) {
                                return error(validationError);
                            }
                            try {
                                ModelSummary created =
                                        ApsSecurityContext.runAs(
                                                exchange,
                                                () ->
                                                        gateway.createFormModel(
                                                                name, description, formJson));
                                return CallToolResult.builder()
                                        .addTextContent(describe("Created form", created))
                                        .build();
                            } catch (RuntimeException e) {
                                return error("create_form_model failed: " + message(e));
                            }
                        })
                .build();
    }

    private static SyncToolSpecification updateFormModel(ApsModelGateway gateway) {
        Tool tool =
                Tool.builder()
                        .name("update_form_model")
                        .description("Save a new version of a form from form-definition JSON.")
                        .inputSchema(
                                Map.of(
                                        "type", "object",
                                        "required", List.of("id", "formJson"),
                                        "properties",
                                                Map.of(
                                                        "id", Map.of("type", "integer"),
                                                        "formJson", Map.of("type", "string"),
                                                        "comment", Map.of("type", "string"))))
                        .build();
        return SyncToolSpecification.builder()
                .tool(tool)
                .callHandler(
                        (exchange, request) -> {
                            Map<String, Object> args = request.arguments();
                            Long id = longArg(args.get("id"));
                            if (id == null) {
                                return error("'id' is required and must be an integer.");
                            }
                            String formJson = str(args.get("formJson"));
                            String comment = str(args.get("comment"));
                            String validationError = validate(formJson);
                            if (validationError != null) {
                                return error(validationError);
                            }
                            long modelId = id;
                            try {
                                ModelSummary saved =
                                        ApsSecurityContext.runAs(
                                                exchange,
                                                () ->
                                                        gateway.updateFormModel(
                                                                modelId, formJson, comment));
                                return CallToolResult.builder()
                                        .addTextContent(describe("Updated form", saved))
                                        .build();
                            } catch (RuntimeException e) {
                                return error("update_form_model failed: " + message(e));
                            }
                        })
                .build();
    }

    /** Returns an error message when the form JSON is invalid, or {@code null} when it is valid. */
    static String validate(String formJson) {
        if (formJson == null || formJson.isBlank()) {
            return "'formJson' is required.";
        }
        JsonNode root;
        try {
            root = MAPPER.readTree(formJson);
        } catch (Exception e) {
            return "'formJson' is not valid JSON: " + message(e);
        }
        if (!root.isObject()) {
            return "'formJson' must be a JSON object with a 'fields' array.";
        }
        JsonNode fields = root.get("fields");
        if (fields == null || !fields.isArray()) {
            return "'formJson' must have a 'fields' array of field definitions.";
        }
        Set<String> unknown = new TreeSet<>();
        List<String> structural = new ArrayList<>();
        validateFieldsNode(fields, unknown, structural);
        if (!structural.isEmpty()) {
            return "Invalid form field(s): " + structural;
        }
        if (!unknown.isEmpty()) {
            return "Unsupported field type(s): "
                    + unknown
                    + ". Supported types: "
                    + new TreeSet<>(SUPPORTED_TYPES);
        }
        return null;
    }

    /**
     * Validate a {@code fields} value. Type checking is scoped to real field entries so non-field
     * nodes elsewhere (e.g. a container's column keys, variable references) never trip it. A
     * {@code fields} value is either an array of field objects, or a container layout object whose
     * values are such arrays.
     */
    private static void validateFieldsNode(
            JsonNode fields, Set<String> unknown, List<String> structural) {
        if (fields.isArray()) {
            for (JsonNode field : fields) {
                validateField(field, unknown, structural);
            }
        } else if (fields.isObject()) {
            fields.forEach(column -> validateFieldsNode(column, unknown, structural));
        }
    }

    private static void validateField(
            JsonNode field, Set<String> unknown, List<String> structural) {
        if (!field.isObject()) {
            structural.add("a field entry is not an object");
            return;
        }
        String id = textOrNull(field, "id");
        String name = textOrNull(field, "name");
        String type = textOrNull(field, "type");
        String label = (id != null) ? id : "<no id>";
        if (id == null) {
            structural.add("a field is missing 'id'");
        }
        if (name == null) {
            structural.add("field '" + label + "' is missing 'name'");
        }
        if (type == null) {
            structural.add("field '" + label + "' is missing 'type'");
        } else if (!SUPPORTED_TYPES.contains(type)) {
            unknown.add(type);
        }
        JsonNode nested = field.get("fields");
        if (nested != null) {
            validateFieldsNode(nested, unknown, structural);
        }
    }

    private static String textOrNull(JsonNode object, String key) {
        JsonNode value = object.get(key);
        return (value != null && value.isTextual() && !value.asText().isBlank())
                ? value.asText()
                : null;
    }

    private static String describe(String action, ModelSummary m) {
        return action + ": id=" + m.id() + " name=" + m.name() + " version=" + m.version();
    }

    private static String str(Object o) {
        return o == null ? null : o.toString();
    }

    private static Long longArg(Object o) {
        if (o instanceof Number n) {
            return n.longValue();
        }
        if (o instanceof String s) {
            try {
                return Long.parseLong(s.trim());
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }

    private static String message(Throwable t) {
        return (t.getMessage() != null) ? t.getMessage() : t.getClass().getSimpleName();
    }

    private static CallToolResult error(String message) {
        return CallToolResult.builder().isError(true).addTextContent(message).build();
    }
}
