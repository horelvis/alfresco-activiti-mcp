package com.activiti.extension.bean.mcp.tools;

import com.activiti.extension.bean.mcp.aps.ApsModelGateway;
import com.activiti.extension.bean.mcp.aps.ApsSecurityContext;
import com.activiti.extension.bean.mcp.aps.ModelSummary;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.modelcontextprotocol.server.McpServerFeatures.SyncToolSpecification;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.Tool;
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
        Set<String> unknown = new TreeSet<>();
        collectUnknownTypes(root, unknown);
        if (!unknown.isEmpty()) {
            return "Unsupported field type(s): "
                    + unknown
                    + ". Supported types: "
                    + new TreeSet<>(SUPPORTED_TYPES);
        }
        return null;
    }

    private static void collectUnknownTypes(JsonNode node, Set<String> unknown) {
        if (node.isObject()) {
            JsonNode type = node.get("type");
            if (node.has("id") && type != null && type.isTextual()) {
                String t = type.asText();
                if (!SUPPORTED_TYPES.contains(t)) {
                    unknown.add(t);
                }
            }
            node.forEach(child -> collectUnknownTypes(child, unknown));
        } else if (node.isArray()) {
            node.forEach(child -> collectUnknownTypes(child, unknown));
        }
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
