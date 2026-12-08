package com.activiti.extension.bean.mcp.aps;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.activiti.extension.testsupport.McpHttpClient;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/** Live app-definition create/publish/deploy against a running APS stack ({@code APS_IT=1}). */
@EnabledIfEnvironmentVariable(named = "APS_IT", matches = "1")
class AppDefinitionIT {

    private static McpHttpClient client;

    private static final String BPMN =
            "<?xml version=\\\"1.0\\\" encoding=\\\"UTF-8\\\"?>"
                    + "<definitions xmlns=\\\"http://www.omg.org/spec/BPMN/20100524/MODEL\\\""
                    + " xmlns:activiti=\\\"http://activiti.org/bpmn\\\""
                    + " targetNamespace=\\\"http://test\\\">"
                    + "<process id=\\\"appproc\\\" name=\\\"App Process\\\">"
                    + "<startEvent id=\\\"start\\\"/>"
                    + "<userTask id=\\\"task1\\\" name=\\\"Do it\\\" activiti:assignee=\\\"$INITIATOR\\\"/>"
                    + "<endEvent id=\\\"end\\\"/>"
                    + "<sequenceFlow id=\\\"f1\\\" sourceRef=\\\"start\\\" targetRef=\\\"task1\\\"/>"
                    + "<sequenceFlow id=\\\"f2\\\" sourceRef=\\\"task1\\\" targetRef=\\\"end\\\"/>"
                    + "</process></definitions>";

    @BeforeAll
    static void setUp() throws Exception {
        client = McpHttpClient.connect();
    }

    @Test
    void create_publish_and_deploy_app_to_user() throws Exception {
        long stamp = System.currentTimeMillis();

        McpHttpClient.ToolResult proc =
                client.callTool(
                        "create_process_model",
                        "{\"name\":\"App Proc " + stamp + "\",\"key\":\"appproc" + stamp
                                + "\",\"bpmnXml\":\"" + BPMN + "\"}");
        assertFalse(proc.isError(), proc.text());
        Long processId = parseId(proc.text());
        assertNotNull(processId, proc.text());

        McpHttpClient.ToolResult app =
                client.callTool(
                        "create_app_definition",
                        "{\"name\":\"App " + stamp + "\",\"processModelIds\":[" + processId + "]}");
        assertFalse(app.isError(), app.text());
        Long appId = parseId(app.text());
        assertNotNull(appId, app.text());

        McpHttpClient.ToolResult published =
                client.callTool(
                        "publish_app_definition",
                        "{\"id\":" + appId + ",\"deployToUser\":true,\"comment\":\"v1\"}");
        assertFalse(published.isError(), published.text());
        assertTrue(published.text().contains("deployed=true"), "expected deploy: " + published.text());
    }

    @Test
    void create_app_with_unknown_process_errors_cleanly() throws Exception {
        McpHttpClient.ToolResult result =
                client.callTool(
                        "create_app_definition",
                        "{\"name\":\"bad app\",\"processModelIds\":[99999999]}");
        assertTrue(result.isError(), "unknown process id should error: " + result.text());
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
