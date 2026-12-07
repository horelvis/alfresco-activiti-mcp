package com.activiti.extension.bean.mcp.tools;

import com.activiti.extension.bean.mcp.aps.ApsModelGateway;
import com.activiti.extension.bean.mcp.aps.ApsSecurityContext;
import com.activiti.extension.bean.mcp.aps.BpmnLayoutHelper;
import com.activiti.extension.bean.mcp.aps.InvalidBpmnException;
import com.activiti.extension.bean.mcp.aps.ModelSummary;
import io.modelcontextprotocol.server.McpServerFeatures.SyncToolSpecification;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.Tool;
import java.util.List;
import java.util.Map;

/** MCP tools that create and version BPMN process models, auto-laying-out missing diagrams. */
public final class ProcessTools {

    private ProcessTools() {}

    public static List<SyncToolSpecification> specifications(ApsModelGateway gateway) {
        return List.of(createProcessModel(gateway), updateProcessModel(gateway));
    }

    private static SyncToolSpecification createProcessModel(ApsModelGateway gateway) {
        Tool tool =
                Tool.builder()
                        .name("create_process_model")
                        .description(
                                "Create a BPMN process model from BPMN 2.0 XML. Diagram layout is"
                                        + " generated automatically when the XML has none.")
                        .inputSchema(
                                Map.of(
                                        "type", "object",
                                        "required", List.of("name", "bpmnXml"),
                                        "properties",
                                                Map.of(
                                                        "name", Map.of("type", "string"),
                                                        "key", Map.of("type", "string"),
                                                        "description", Map.of("type", "string"),
                                                        "bpmnXml", Map.of("type", "string"))))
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
                            String bpmnXml = str(args.get("bpmnXml"));
                            String key = str(args.get("key"));
                            String description = str(args.get("description"));
                            String layouted;
                            try {
                                layouted = BpmnLayoutHelper.ensureDiagramInterchange(bpmnXml);
                            } catch (InvalidBpmnException e) {
                                return error(e.getMessage());
                            }
                            try {
                                ModelSummary created =
                                        ApsSecurityContext.runAs(
                                                exchange,
                                                () ->
                                                        gateway.createProcessModel(
                                                                name, key, description, layouted));
                                return CallToolResult.builder()
                                        .addTextContent(describe("Created process", created))
                                        .build();
                            } catch (RuntimeException e) {
                                return error("create_process_model failed: " + message(e));
                            }
                        })
                .build();
    }

    private static SyncToolSpecification updateProcessModel(ApsModelGateway gateway) {
        Tool tool =
                Tool.builder()
                        .name("update_process_model")
                        .description("Save a new version of a process model from BPMN 2.0 XML.")
                        .inputSchema(
                                Map.of(
                                        "type", "object",
                                        "required", List.of("id", "bpmnXml"),
                                        "properties",
                                                Map.of(
                                                        "id", Map.of("type", "integer"),
                                                        "bpmnXml", Map.of("type", "string"),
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
                            String bpmnXml = str(args.get("bpmnXml"));
                            String comment = str(args.get("comment"));
                            String layouted;
                            try {
                                layouted = BpmnLayoutHelper.ensureDiagramInterchange(bpmnXml);
                            } catch (InvalidBpmnException e) {
                                return error(e.getMessage());
                            }
                            long modelId = id;
                            try {
                                ModelSummary saved =
                                        ApsSecurityContext.runAs(
                                                exchange,
                                                () ->
                                                        gateway.updateProcessModel(
                                                                modelId, layouted, comment));
                                return CallToolResult.builder()
                                        .addTextContent(describe("Updated process", saved))
                                        .build();
                            } catch (RuntimeException e) {
                                return error("update_process_model failed: " + message(e));
                            }
                        })
                .build();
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
