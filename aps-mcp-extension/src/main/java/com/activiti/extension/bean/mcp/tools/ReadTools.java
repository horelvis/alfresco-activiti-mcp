package com.activiti.extension.bean.mcp.tools;

import com.activiti.extension.bean.mcp.aps.ApsModelGateway;
import com.activiti.extension.bean.mcp.aps.ApsSecurityContext;
import com.activiti.extension.bean.mcp.aps.ModelFormat;
import com.activiti.extension.bean.mcp.aps.ModelKind;
import com.activiti.extension.bean.mcp.aps.ModelSummary;
import io.modelcontextprotocol.server.McpServerFeatures.SyncToolSpecification;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.Tool;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/** Read-only MCP tools: {@code list_models} and {@code get_model}. */
public final class ReadTools {

    private ReadTools() {}

    public static List<SyncToolSpecification> specifications(ApsModelGateway gateway) {
        return List.of(listModels(gateway), getModel(gateway));
    }

    private static SyncToolSpecification listModels(ApsModelGateway gateway) {
        Tool tool =
                Tool.builder()
                        .name("list_models")
                        .description(
                                "List APS models visible to the current user. Optional 'type' "
                                        + "(process|form|app) and 'name' substring filter.")
                        .inputSchema(
                                Map.of(
                                        "type", "object",
                                        "properties",
                                                Map.of(
                                                        "type",
                                                                Map.of(
                                                                        "type", "string",
                                                                        "enum",
                                                                                List.of(
                                                                                        "process",
                                                                                        "form",
                                                                                        "app")),
                                                        "name", Map.of("type", "string"))))
                        .build();
        return SyncToolSpecification.builder()
                .tool(tool)
                .callHandler(
                        (exchange, request) -> {
                            Map<String, Object> args = request.arguments();
                            ModelKind kind;
                            try {
                                kind = optionalKind(args.get("type"));
                            } catch (IllegalArgumentException e) {
                                return error(
                                        "Unknown type '"
                                                + args.get("type")
                                                + "'. Valid values: process, form, app.");
                            }
                            String name = string(args.get("name"));
                            ModelKind kindArg = kind;
                            try {
                                List<ModelSummary> models =
                                        ApsSecurityContext.runAs(
                                                exchange, () -> gateway.listModels(kindArg, name));
                                String body =
                                        models.isEmpty()
                                                ? "No models found."
                                                : models.stream()
                                                        .map(ReadTools::line)
                                                        .collect(Collectors.joining("\n"));
                                return CallToolResult.builder().addTextContent(body).build();
                            } catch (RuntimeException e) {
                                return error("list_models failed: " + message(e));
                            }
                        })
                .build();
    }

    private static SyncToolSpecification getModel(ApsModelGateway gateway) {
        Tool tool =
                Tool.builder()
                        .name("get_model")
                        .description(
                                "Get a model's definition. 'format' one of "
                                        + "bpmn|form_json|app_json|editor_json.")
                        .inputSchema(
                                Map.of(
                                        "type", "object",
                                        "required", List.of("id", "format"),
                                        "properties",
                                                Map.of(
                                                        "id", Map.of("type", "integer"),
                                                        "format",
                                                                Map.of(
                                                                        "type", "string",
                                                                        "enum",
                                                                                List.of(
                                                                                        "bpmn",
                                                                                        "form_json",
                                                                                        "app_json",
                                                                                        "editor_json")))))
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
                            ModelFormat format;
                            try {
                                format =
                                        ModelFormat.valueOf(
                                                string(args.get("format"))
                                                        .toUpperCase(Locale.ROOT));
                            } catch (IllegalArgumentException | NullPointerException e) {
                                return error(
                                        "Unknown format. Valid values: bpmn, form_json, app_json,"
                                                + " editor_json.");
                            }
                            ModelFormat fmt = format;
                            long modelId = id;
                            try {
                                String definition =
                                        ApsSecurityContext.runAs(
                                                exchange,
                                                () -> gateway.getModelDefinition(modelId, fmt));
                                return CallToolResult.builder().addTextContent(definition).build();
                            } catch (RuntimeException e) {
                                return error("get_model failed: " + message(e));
                            }
                        })
                .build();
    }

    private static ModelKind optionalKind(Object raw) {
        String s = string(raw);
        if (s == null || s.isBlank()) {
            return null;
        }
        return ModelKind.valueOf(s.toUpperCase(Locale.ROOT));
    }

    private static String line(ModelSummary m) {
        return m.id() + "\t" + m.kind() + "\tv" + m.version() + "\t" + m.name();
    }

    private static String string(Object o) {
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

    private static CallToolResult error(String message) {
        return CallToolResult.builder().isError(true).addTextContent(message).build();
    }

    private static String message(Throwable t) {
        return (t.getMessage() != null) ? t.getMessage() : t.getClass().getSimpleName();
    }
}
