package com.activiti.extension.testsupport;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Minimal MCP Streamable-HTTP client for integration tests. Obtains a Keycloak bearer via {@code
 * scripts/mcp-auth-headers.sh}, performs the initialize handshake, and exposes tools/list and
 * tools/call. Not production code; test support only.
 */
public final class McpHttpClient {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String ACCEPT = "application/json, text/event-stream";

    private final HttpClient http = HttpClient.newHttpClient();
    private final String endpoint;
    private final String authorization;
    private final AtomicInteger ids = new AtomicInteger(1);
    private String sessionId;

    private McpHttpClient(String endpoint, String authorization) {
        this.endpoint = endpoint;
        this.authorization = authorization;
    }

    public static McpHttpClient connect() throws Exception {
        String endpoint =
                System.getenv()
                        .getOrDefault(
                                "APS_MCP_ENDPOINT",
                                "http://localhost:8080/activiti-app/api/enterprise/mcp");
        McpHttpClient client = new McpHttpClient(endpoint, authHeader());
        client.initialize();
        return client;
    }

    private static String authHeader() throws Exception {
        Process p =
                new ProcessBuilder("bash", "../scripts/mcp-auth-headers.sh")
                        .redirectErrorStream(false)
                        .start();
        String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        p.waitFor();
        return MAPPER.readTree(out).get("Authorization").asText();
    }

    private void initialize() throws Exception {
        String body =
                "{\"jsonrpc\":\"2.0\",\"id\":"
                        + ids.getAndIncrement()
                        + ",\"method\":\"initialize\",\"params\":{\"protocolVersion\":\"2025-06-18\",\"capabilities\":{},\"clientInfo\":{\"name\":\"it\",\"version\":\"0\"}}}";
        HttpRequest req =
                HttpRequest.newBuilder(URI.create(endpoint))
                        .header("Authorization", authorization)
                        .header("Accept", ACCEPT)
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(body))
                        .build();
        HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() != 200) {
            throw new IllegalStateException("initialize failed: HTTP " + resp.statusCode());
        }
        this.sessionId =
                resp.headers()
                        .firstValue("mcp-session-id")
                        .orElse(resp.headers().firstValue("Mcp-Session-Id").orElse(null));
        sendNotification("notifications/initialized");
    }

    private void sendNotification(String method) throws Exception {
        String body = "{\"jsonrpc\":\"2.0\",\"method\":\"" + method + "\"}";
        HttpRequest.Builder b =
                HttpRequest.newBuilder(URI.create(endpoint))
                        .header("Authorization", authorization)
                        .header("Accept", ACCEPT)
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(body));
        if (sessionId != null) {
            b.header("Mcp-Session-Id", sessionId);
        }
        http.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    private JsonNode rpc(String method, String paramsJson) throws Exception {
        String body =
                "{\"jsonrpc\":\"2.0\",\"id\":"
                        + ids.getAndIncrement()
                        + ",\"method\":\""
                        + method
                        + "\""
                        + (paramsJson == null ? "" : ",\"params\":" + paramsJson)
                        + "}";
        HttpRequest.Builder b =
                HttpRequest.newBuilder(URI.create(endpoint))
                        .header("Authorization", authorization)
                        .header("Accept", ACCEPT)
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(body));
        if (sessionId != null) {
            b.header("Mcp-Session-Id", sessionId);
        }
        HttpResponse<String> resp = http.send(b.build(), HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() != 200) {
            throw new IllegalStateException(method + " failed: HTTP " + resp.statusCode());
        }
        return MAPPER.readTree(extractJson(resp.body())).get("result");
    }

    /** Streamable HTTP may answer as JSON or as an SSE frame; return the JSON-RPC envelope. */
    private static String extractJson(String body) {
        String trimmed = body.stripLeading();
        if (trimmed.startsWith("{")) {
            return trimmed;
        }
        for (String line : body.split("\n")) {
            String l = line.trim();
            if (l.startsWith("data:")) {
                return l.substring("data:".length()).trim();
            }
        }
        return body;
    }

    public List<String> listToolNames() throws Exception {
        JsonNode result = rpc("tools/list", "{}");
        List<String> names = new ArrayList<>();
        for (JsonNode t : result.get("tools")) {
            names.add(t.get("name").asText());
        }
        return names;
    }

    public ToolResult callTool(String name, String argumentsJson) throws Exception {
        JsonNode result =
                rpc("tools/call", "{\"name\":\"" + name + "\",\"arguments\":" + argumentsJson + "}");
        StringBuilder text = new StringBuilder();
        if (result.has("content")) {
            for (JsonNode c : result.get("content")) {
                if ("text".equals(c.path("type").asText()) || c.has("text")) {
                    text.append(c.path("text").asText());
                }
            }
        }
        boolean isError = result.path("isError").asBoolean(false);
        return new ToolResult(isError, text.toString());
    }

    /** First model id of the given type from list_models, or null if none. */
    public Long firstModelId(String type) throws Exception {
        ToolResult r = callTool("list_models", "{\"type\":\"" + type + "\"}");
        for (String line : r.text().split("\n")) {
            String[] cols = line.split("\t");
            if (cols.length >= 1) {
                try {
                    return Long.parseLong(cols[0].trim());
                } catch (NumberFormatException ignored) {
                    // "No models found." etc.
                }
            }
        }
        return null;
    }

    /** POST initialize with an arbitrary bearer; return the HTTP status (for auth checks). */
    public static int initializeStatusWithToken(String token) throws Exception {
        String endpoint =
                System.getenv()
                        .getOrDefault(
                                "APS_MCP_ENDPOINT",
                                "http://localhost:8080/activiti-app/api/enterprise/mcp");
        String body =
                "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\",\"params\":{\"protocolVersion\":\"2025-06-18\",\"capabilities\":{},\"clientInfo\":{\"name\":\"it\",\"version\":\"0\"}}}";
        HttpRequest req =
                HttpRequest.newBuilder(URI.create(endpoint))
                        .header("Authorization", "Bearer " + token)
                        .header("Accept", ACCEPT)
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(body))
                        .build();
        return HttpClient.newHttpClient()
                .send(req, HttpResponse.BodyHandlers.discarding())
                .statusCode();
    }

    /** Result of a tools/call. */
    public record ToolResult(boolean isError, String text) {}
}
