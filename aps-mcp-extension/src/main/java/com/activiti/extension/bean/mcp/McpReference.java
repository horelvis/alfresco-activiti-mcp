package com.activiti.extension.bean.mcp;

import io.modelcontextprotocol.server.McpServerFeatures.SyncResourceSpecification;
import io.modelcontextprotocol.spec.McpSchema.ReadResourceResult;
import io.modelcontextprotocol.spec.McpSchema.Resource;
import io.modelcontextprotocol.spec.McpSchema.TextResourceContents;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Registers static reference documentation as MCP resources, so an agent can read how APS models
 * are shaped (field types, how a user task links to a form) without guessing.
 */
public final class McpReference {

    private static final String URI = "aps://reference/form-and-task";
    private static final String NAME = "form-and-task-reference";
    private static final String MIME = "text/markdown";
    private static final String CLASSPATH = "/mcp/form-and-task-reference.md";

    private McpReference() {}

    /** Register every reference resource with the given server. */
    public static void register(ApsMcpServer server) {
        server.addResource(formAndTaskReference());
    }

    static SyncResourceSpecification formAndTaskReference() {
        String markdown = load();
        Resource resource =
                Resource.builder(URI, NAME)
                        .description(
                                "APS form field types and how a user task references a form"
                                        + " (property 'formreference' by model id).")
                        .mimeType(MIME)
                        .build();
        return new SyncResourceSpecification(
                resource,
                (exchange, request) ->
                        new ReadResourceResult(
                                List.of(new TextResourceContents(URI, MIME, markdown))));
    }

    private static String load() {
        try (InputStream in = McpReference.class.getResourceAsStream(CLASSPATH)) {
            if (in == null) {
                throw new IllegalStateException("Reference resource missing: " + CLASSPATH);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
