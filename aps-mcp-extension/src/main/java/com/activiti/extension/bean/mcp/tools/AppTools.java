package com.activiti.extension.bean.mcp.tools;

import com.activiti.extension.bean.mcp.aps.ApsModelGateway;
import com.activiti.extension.bean.mcp.aps.ApsSecurityContext;
import com.activiti.extension.bean.mcp.aps.ModelSummary;
import com.activiti.extension.bean.mcp.aps.PublishResult;
import io.modelcontextprotocol.server.McpServerFeatures.SyncToolSpecification;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.Tool;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** MCP tools that create, version, and publish APS app definitions. */
public final class AppTools {

    private AppTools() {}

    public static List<SyncToolSpecification> specifications(ApsModelGateway gateway) {
        return List.of(
                createAppDefinition(gateway),
                updateAppDefinition(gateway),
                publishAppDefinition(gateway));
    }

    private static SyncToolSpecification createAppDefinition(ApsModelGateway gateway) {
        Tool tool =
                Tool.builder()
                        .name("create_app_definition")
                        .description(
                                "Create an app definition that bundles the given process models so"
                                        + " they can be published and started by users.")
                        .inputSchema(
                                Map.of(
                                        "type", "object",
                                        "required", List.of("name", "processModelIds"),
                                        "properties",
                                                Map.of(
                                                        "name", Map.of("type", "string"),
                                                        "description", Map.of("type", "string"),
                                                        "icon", Map.of("type", "string"),
                                                        "theme", Map.of("type", "string"),
                                                        "processModelIds",
                                                                Map.of(
                                                                        "type", "array",
                                                                        "items",
                                                                                Map.of(
                                                                                        "type",
                                                                                        "integer")))))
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
                            List<Long> ids = longList(args.get("processModelIds"));
                            if (ids.isEmpty()) {
                                return error("'processModelIds' must list at least one process id.");
                            }
                            String description = str(args.get("description"));
                            String icon = str(args.get("icon"));
                            String theme = str(args.get("theme"));
                            try {
                                ModelSummary created =
                                        ApsSecurityContext.runAs(
                                                exchange,
                                                () ->
                                                        gateway.createAppDefinition(
                                                                name, description, icon, theme,
                                                                ids));
                                return CallToolResult.builder()
                                        .addTextContent(describe("Created app", created))
                                        .build();
                            } catch (RuntimeException e) {
                                return error("create_app_definition failed: " + message(e));
                            }
                        })
                .build();
    }

    private static SyncToolSpecification updateAppDefinition(ApsModelGateway gateway) {
        Tool tool =
                Tool.builder()
                        .name("update_app_definition")
                        .description(
                                "Update an app definition's name, description, or process model"
                                        + " list. Omitted fields are left unchanged.")
                        .inputSchema(
                                Map.of(
                                        "type", "object",
                                        "required", List.of("id"),
                                        "properties",
                                                Map.of(
                                                        "id", Map.of("type", "integer"),
                                                        "name", Map.of("type", "string"),
                                                        "description", Map.of("type", "string"),
                                                        "processModelIds",
                                                                Map.of(
                                                                        "type", "array",
                                                                        "items",
                                                                                Map.of(
                                                                                        "type",
                                                                                        "integer")))))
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
                            String name = str(args.get("name"));
                            String description = str(args.get("description"));
                            List<Long> ids =
                                    args.containsKey("processModelIds")
                                            ? longList(args.get("processModelIds"))
                                            : null;
                            long modelId = id;
                            try {
                                ModelSummary saved =
                                        ApsSecurityContext.runAs(
                                                exchange,
                                                () ->
                                                        gateway.updateAppDefinition(
                                                                modelId, name, description, ids));
                                return CallToolResult.builder()
                                        .addTextContent(describe("Updated app", saved))
                                        .build();
                            } catch (RuntimeException e) {
                                return error("update_app_definition failed: " + message(e));
                            }
                        })
                .build();
    }

    private static SyncToolSpecification publishAppDefinition(ApsModelGateway gateway) {
        Tool tool =
                Tool.builder()
                        .name("publish_app_definition")
                        .description(
                                "Publish an app definition. By default it is also deployed to the"
                                        + " calling user so its processes become startable.")
                        .inputSchema(
                                Map.of(
                                        "type", "object",
                                        "required", List.of("id"),
                                        "properties",
                                                Map.of(
                                                        "id", Map.of("type", "integer"),
                                                        "comment", Map.of("type", "string"),
                                                        "deployToUser",
                                                                Map.of("type", "boolean"))))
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
                            String comment = str(args.get("comment"));
                            boolean deployToUser = boolArg(args.get("deployToUser"), true);
                            long modelId = id;
                            try {
                                PublishResult result =
                                        ApsSecurityContext.runAs(
                                                exchange,
                                                () ->
                                                        gateway.publishAppDefinition(
                                                                modelId, comment, deployToUser));
                                return CallToolResult.builder()
                                        .addTextContent(
                                                "Published app: id="
                                                        + result.appId()
                                                        + " deployed="
                                                        + result.deployed()
                                                        + " "
                                                        + result.message())
                                        .build();
                            } catch (RuntimeException e) {
                                return error("publish_app_definition failed: " + message(e));
                            }
                        })
                .build();
    }

    private static String describe(String action, ModelSummary m) {
        return action + ": id=" + m.id() + " name=" + m.name() + " version=" + m.version();
    }

    private static List<Long> longList(Object o) {
        List<Long> result = new ArrayList<>();
        if (o instanceof List<?> list) {
            for (Object item : list) {
                Long v = longArg(item);
                if (v != null) {
                    result.add(v);
                }
            }
        }
        return result;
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

    private static boolean boolArg(Object o, boolean dflt) {
        if (o instanceof Boolean b) {
            return b;
        }
        if (o instanceof String s) {
            return Boolean.parseBoolean(s.trim());
        }
        return dflt;
    }

    private static String message(Throwable t) {
        return (t.getMessage() != null) ? t.getMessage() : t.getClass().getSimpleName();
    }

    private static CallToolResult error(String message) {
        return CallToolResult.builder().isError(true).addTextContent(message).build();
    }
}
