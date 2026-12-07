package com.activiti.extension.bean.mcp.aps;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.activiti.extension.testsupport.McpHttpClient;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/** Live round-trip of the form tools against a running APS stack ({@code APS_IT=1}). */
@EnabledIfEnvironmentVariable(named = "APS_IT", matches = "1")
class FormModelIT {

    private static McpHttpClient client;

    // JSON embedded as an argument string; inner quotes escaped for the enclosing JSON payload.
    private static final String ONE_FIELD =
            "{\\\"fields\\\":[{\\\"id\\\":\\\"fullName\\\",\\\"name\\\":\\\"Full name\\\","
                    + "\\\"type\\\":\\\"text\\\",\\\"required\\\":true}]}";

    private static final String TWO_FIELDS =
            "{\\\"fields\\\":[{\\\"id\\\":\\\"fullName\\\",\\\"name\\\":\\\"Full name\\\","
                    + "\\\"type\\\":\\\"text\\\",\\\"required\\\":true},"
                    + "{\\\"id\\\":\\\"amount\\\",\\\"name\\\":\\\"Amount\\\",\\\"type\\\":\\\"amount\\\"}]}";

    @BeforeAll
    static void setUp() throws Exception {
        client = McpHttpClient.connect();
    }

    @Test
    void create_then_update_form_round_trips_json() throws Exception {
        String name = "IT Form " + System.currentTimeMillis();

        McpHttpClient.ToolResult created =
                client.callTool(
                        "create_form_model",
                        "{\"name\":\"" + name + "\",\"formJson\":\"" + ONE_FIELD + "\"}");
        assertFalse(created.isError(), created.text());
        Long id = parseId(created.text());
        assertNotNull(id, "created id in: " + created.text());

        McpHttpClient.ToolResult form =
                client.callTool("get_model", "{\"id\":" + id + ",\"format\":\"form_json\"}");
        assertFalse(form.isError(), form.text());
        assertTrue(form.text().contains("fullName"), "form JSON should hold the field: " + form.text());

        McpHttpClient.ToolResult updated =
                client.callTool(
                        "update_form_model",
                        "{\"id\":" + id + ",\"formJson\":\"" + TWO_FIELDS + "\",\"comment\":\"add amount\"}");
        assertFalse(updated.isError(), updated.text());
        assertTrue(updated.text().contains("version=2"), "expected version bump: " + updated.text());

        McpHttpClient.ToolResult form2 =
                client.callTool("get_model", "{\"id\":" + id + ",\"format\":\"form_json\"}");
        assertTrue(form2.text().contains("amount"), "updated form should hold new field: " + form2.text());
    }

    @Test
    void create_rejects_unknown_field_type() throws Exception {
        McpHttpClient.ToolResult result =
                client.callTool(
                        "create_form_model",
                        "{\"name\":\"bad\",\"formJson\":\"{\\\"fields\\\":[{\\\"id\\\":\\\"f\\\","
                                + "\\\"name\\\":\\\"n\\\",\\\"type\\\":\\\"bogus\\\"}]}\"}");
        assertTrue(result.isError(), "unknown field type should be a tool error");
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
