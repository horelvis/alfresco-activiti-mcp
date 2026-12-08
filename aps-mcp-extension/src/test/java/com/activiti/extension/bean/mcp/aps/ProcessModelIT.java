package com.activiti.extension.bean.mcp.aps;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.activiti.extension.testsupport.McpHttpClient;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/** Live round-trip of the process tools against a running APS stack ({@code APS_IT=1}). */
@EnabledIfEnvironmentVariable(named = "APS_IT", matches = "1")
class ProcessModelIT {

    private static McpHttpClient client;

    private static final String NO_DI =
            "<?xml version=\\\"1.0\\\" encoding=\\\"UTF-8\\\"?>"
                    + "<definitions xmlns=\\\"http://www.omg.org/spec/BPMN/20100524/MODEL\\\""
                    + " xmlns:activiti=\\\"http://activiti.org/bpmn\\\""
                    + " targetNamespace=\\\"http://test\\\">"
                    + "<process id=\\\"itproc\\\" name=\\\"IT Process\\\">"
                    + "<startEvent id=\\\"start\\\"/>"
                    + "<userTask id=\\\"task1\\\" name=\\\"Review\\\"/>"
                    + "<endEvent id=\\\"end\\\"/>"
                    + "<sequenceFlow id=\\\"f1\\\" sourceRef=\\\"start\\\" targetRef=\\\"task1\\\"/>"
                    + "<sequenceFlow id=\\\"f2\\\" sourceRef=\\\"task1\\\" targetRef=\\\"end\\\"/>"
                    + "</process></definitions>";

    private static final String NO_DI_TWO_TASKS =
            "<?xml version=\\\"1.0\\\" encoding=\\\"UTF-8\\\"?>"
                    + "<definitions xmlns=\\\"http://www.omg.org/spec/BPMN/20100524/MODEL\\\""
                    + " xmlns:activiti=\\\"http://activiti.org/bpmn\\\""
                    + " targetNamespace=\\\"http://test\\\">"
                    + "<process id=\\\"itproc\\\" name=\\\"IT Process\\\">"
                    + "<startEvent id=\\\"start\\\"/>"
                    + "<userTask id=\\\"task1\\\" name=\\\"Review\\\"/>"
                    + "<userTask id=\\\"task2\\\" name=\\\"Approve\\\"/>"
                    + "<endEvent id=\\\"end\\\"/>"
                    + "<sequenceFlow id=\\\"f1\\\" sourceRef=\\\"start\\\" targetRef=\\\"task1\\\"/>"
                    + "<sequenceFlow id=\\\"f2\\\" sourceRef=\\\"task1\\\" targetRef=\\\"task2\\\"/>"
                    + "<sequenceFlow id=\\\"f3\\\" sourceRef=\\\"task2\\\" targetRef=\\\"end\\\"/>"
                    + "</process></definitions>";

    @BeforeAll
    static void setUp() throws Exception {
        client = McpHttpClient.connect();
    }

    @Test
    void create_then_update_process_round_trips_bpmn_with_layout() throws Exception {
        String name = "IT Process " + System.currentTimeMillis();

        McpHttpClient.ToolResult created =
                client.callTool(
                        "create_process_model",
                        "{\"name\":\"" + name + "\",\"key\":\"itproc\",\"bpmnXml\":\"" + NO_DI + "\"}");
        assertFalse(created.isError(), created.text());
        Long id = parseId(created.text());
        assertNotNull(id, "created id in: " + created.text());

        McpHttpClient.ToolResult bpmn =
                client.callTool("get_model", "{\"id\":" + id + ",\"format\":\"bpmn\"}");
        assertFalse(bpmn.isError(), bpmn.text());
        assertTrue(bpmn.text().contains("BPMNShape"), "expected DI shapes: " + bpmn.text());

        McpHttpClient.ToolResult updated =
                client.callTool(
                        "update_process_model",
                        "{\"id\":" + id + ",\"bpmnXml\":\"" + NO_DI_TWO_TASKS + "\",\"comment\":\"add approve\"}");
        assertFalse(updated.isError(), updated.text());
        assertTrue(updated.text().contains("version=2"), "expected version bump: " + updated.text());
    }

    @Test
    void create_rejects_malformed_bpmn() throws Exception {
        McpHttpClient.ToolResult result =
                client.callTool(
                        "create_process_model",
                        "{\"name\":\"bad\",\"bpmnXml\":\"not valid bpmn <<\"}");
        assertTrue(result.isError(), "malformed BPMN should be a tool error");
    }

    private static Long parseId(String text) {
        int i = text.indexOf("id=");
        if (i < 0) {
            return null;
        }
        StringBuilder sb = new StringBuilder();
        for (int j = i + 3; j < text.length() && Character.isDigit(text.charAt(j)); j++) {
            sb.append(text.charAt(j));
        }
        return sb.length() == 0 ? null : Long.parseLong(sb.toString());
    }
}
