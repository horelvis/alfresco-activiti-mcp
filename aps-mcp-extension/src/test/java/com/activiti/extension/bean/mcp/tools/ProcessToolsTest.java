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

class ProcessToolsTest {

    static class FakeGateway implements ApsModelGateway {
        String seenName;
        String seenKey;
        String seenBpmn;
        Long updatedId;
        String updateBpmn;
        ModelSummary toReturn = new ModelSummary(7L, "P", ModelKind.PROCESS, 1);

        @Override
        public List<ModelSummary> listModels(ModelKind kind, String nameFilter) {
            return List.of();
        }

        @Override
        public String getModelDefinition(long id, ModelFormat format) {
            return "";
        }

        @Override
        public ModelSummary createProcessModel(
                String name, String key, String description, String bpmnXml) {
            this.seenName = name;
            this.seenKey = key;
            this.seenBpmn = bpmnXml;
            return toReturn;
        }

        @Override
        public ModelSummary updateProcessModel(long id, String bpmnXml, String comment) {
            this.updatedId = id;
            this.updateBpmn = bpmnXml;
            return new ModelSummary(id, "P", ModelKind.PROCESS, 2);
        }
    }

    private static final String NO_DI =
            "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                    + "<definitions xmlns=\"http://www.omg.org/spec/BPMN/20100524/MODEL\""
                    + " targetNamespace=\"http://test\">"
                    + "<process id=\"p1\" name=\"P1\">"
                    + "<startEvent id=\"start\"/>"
                    + "<userTask id=\"task1\" name=\"Review\"/>"
                    + "<endEvent id=\"end\"/>"
                    + "<sequenceFlow id=\"f1\" sourceRef=\"start\" targetRef=\"task1\"/>"
                    + "<sequenceFlow id=\"f2\" sourceRef=\"task1\" targetRef=\"end\"/>"
                    + "</process></definitions>";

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
    void create_process_model_forwards_fields_and_layouts_xml() {
        FakeGateway gw = new FakeGateway();

        CallToolResult result =
                invoke(
                        ProcessTools.specifications(gw),
                        "create_process_model",
                        Map.of("name", "Onboarding", "key", "onb", "bpmnXml", NO_DI));

        assertEquals("Onboarding", gw.seenName);
        assertEquals("onb", gw.seenKey);
        assertNotNull(gw.seenBpmn);
        assertTrue(gw.seenBpmn.contains("BPMNShape"), "gateway should receive layouted BPMN");
        assertTrue(text(result).contains("7"), text(result));
    }

    @Test
    void create_rejects_malformed_bpmn() {
        FakeGateway gw = new FakeGateway();

        CallToolResult result =
                invoke(
                        ProcessTools.specifications(gw),
                        "create_process_model",
                        Map.of("name", "X", "key", "x", "bpmnXml", "garbage <<"));

        assertTrue(Boolean.TRUE.equals(result.isError()), "malformed BPMN should error");
        assertTrue(gw.seenBpmn == null, "gateway must not be called on bad input");
    }

    @Test
    void update_requires_id() {
        FakeGateway gw = new FakeGateway();

        CallToolResult result =
                invoke(
                        ProcessTools.specifications(gw),
                        "update_process_model",
                        Map.of("bpmnXml", NO_DI));

        assertTrue(Boolean.TRUE.equals(result.isError()), "missing id should error");
    }

    @Test
    void update_forwards_id_and_layouts_xml() {
        FakeGateway gw = new FakeGateway();

        CallToolResult result =
                invoke(
                        ProcessTools.specifications(gw),
                        "update_process_model",
                        Map.of("id", 42, "bpmnXml", NO_DI));

        assertEquals(42L, gw.updatedId);
        assertTrue(gw.updateBpmn.contains("BPMNShape"), gw.updateBpmn);
        assertTrue(text(result).contains("42"), text(result));
    }
}
