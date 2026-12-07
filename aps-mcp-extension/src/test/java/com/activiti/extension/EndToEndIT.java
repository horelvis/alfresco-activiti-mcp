package com.activiti.extension;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.activiti.extension.testsupport.McpHttpClient;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/**
 * Full MCP round-trip against a running APS stack ({@code APS_IT=1}): build a form, a process whose
 * user task references that form by id, bundle it in an app, and publish it to the calling user.
 */
@EnabledIfEnvironmentVariable(named = "APS_IT", matches = "1")
class EndToEndIT {

    private static McpHttpClient client;

    private static final String FORM =
            "{\\\"fields\\\":[{\\\"id\\\":\\\"reason\\\",\\\"name\\\":\\\"Reason\\\","
                    + "\\\"type\\\":\\\"multi-line-text\\\",\\\"required\\\":true}]}";

    @BeforeAll
    static void setUp() throws Exception {
        client = McpHttpClient.connect();
    }

    @Test
    void build_form_process_app_and_publish() throws Exception {
        long stamp = System.currentTimeMillis();

        // 1) Form
        McpHttpClient.ToolResult form =
                client.callTool(
                        "create_form_model",
                        "{\"name\":\"E2E Form " + stamp + "\",\"formJson\":\"" + FORM + "\"}");
        assertFalse(form.isError(), form.text());
        Long formId = parseId(form.text());
        assertNotNull(formId, form.text());

        // 2) Process whose user task references the form by id (activiti:formKey = form model id)
        String bpmn =
                "<?xml version=\\\"1.0\\\" encoding=\\\"UTF-8\\\"?>"
                        + "<definitions xmlns=\\\"http://www.omg.org/spec/BPMN/20100524/MODEL\\\""
                        + " xmlns:activiti=\\\"http://activiti.org/bpmn\\\""
                        + " targetNamespace=\\\"http://test\\\">"
                        + "<process id=\\\"e2eproc" + stamp + "\\\" name=\\\"E2E Process\\\">"
                        + "<startEvent id=\\\"start\\\"/>"
                        + "<userTask id=\\\"task1\\\" name=\\\"Review\\\""
                        + " activiti:assignee=\\\"$INITIATOR\\\" activiti:formKey=\\\"" + formId + "\\\"/>"
                        + "<endEvent id=\\\"end\\\"/>"
                        + "<sequenceFlow id=\\\"f1\\\" sourceRef=\\\"start\\\" targetRef=\\\"task1\\\"/>"
                        + "<sequenceFlow id=\\\"f2\\\" sourceRef=\\\"task1\\\" targetRef=\\\"end\\\"/>"
                        + "</process></definitions>";
        McpHttpClient.ToolResult proc =
                client.callTool(
                        "create_process_model",
                        "{\"name\":\"E2E Process " + stamp + "\",\"key\":\"e2eproc" + stamp
                                + "\",\"bpmnXml\":\"" + bpmn + "\"}");
        assertFalse(proc.isError(), proc.text());
        Long processId = parseId(proc.text());
        assertNotNull(processId, proc.text());

        // 3) App bundling the process
        McpHttpClient.ToolResult app =
                client.callTool(
                        "create_app_definition",
                        "{\"name\":\"E2E App " + stamp + "\",\"processModelIds\":[" + processId + "]}");
        assertFalse(app.isError(), app.text());
        Long appId = parseId(app.text());
        assertNotNull(appId, app.text());

        // 4) Publish + deploy to the calling user
        McpHttpClient.ToolResult published =
                client.callTool(
                        "publish_app_definition",
                        "{\"id\":" + appId + ",\"deployToUser\":true,\"comment\":\"e2e\"}");
        assertFalse(published.isError(), published.text());
        assertTrue(published.text().contains("deployed=true"), published.text());

        // 5) list_models shows all three artifacts
        McpHttpClient.ToolResult list = client.callTool("list_models", "{}");
        assertFalse(list.isError(), list.text());
        String text = list.text();
        assertTrue(text.contains(String.valueOf(formId)), "form missing from list: " + text);
        assertTrue(text.contains(String.valueOf(processId)), "process missing from list: " + text);
        assertTrue(text.contains(String.valueOf(appId)), "app missing from list: " + text);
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
