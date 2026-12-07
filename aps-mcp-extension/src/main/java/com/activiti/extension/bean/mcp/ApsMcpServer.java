package com.activiti.extension.bean.mcp;

import com.activiti.extension.bean.mcp.aps.ApsSecurityContext;
import io.modelcontextprotocol.json.McpJsonMapper;
import io.modelcontextprotocol.json.jackson2.JacksonMcpJsonMapperSupplier;
import io.modelcontextprotocol.server.McpServer;
import io.modelcontextprotocol.server.McpServerFeatures.SyncResourceSpecification;
import io.modelcontextprotocol.server.McpServerFeatures.SyncToolSpecification;
import io.modelcontextprotocol.server.McpSyncServer;
import io.modelcontextprotocol.server.transport.HttpServletStreamableServerTransportProvider;
import io.modelcontextprotocol.spec.McpSchema.ServerCapabilities;
import jakarta.servlet.http.HttpServlet;

/**
 * Owns the MCP sync server and its Streamable HTTP servlet transport for the APS extension.
 *
 * <p>The transport is an {@link HttpServlet} mounted by the API layer at {@code
 * /activiti-app/api/enterprise/mcp}; because it lives behind the APS {@code /api} security filter,
 * every MCP request is already authenticated as an APS user before any tool runs. Tool
 * specifications are added through {@link #addTool(SyncToolSpecification)} by the tool tasks, and
 * reference resources through {@link #addResource(SyncResourceSpecification)}.
 */
public class ApsMcpServer {

    private static final String SERVER_NAME = "aps-mcp";
    private static final String SERVER_VERSION = "0.1.0";
    private static final String MCP_ENDPOINT = "/mcp";

    private final HttpServletStreamableServerTransportProvider transport;
    private final McpSyncServer server;

    public ApsMcpServer() {
        McpJsonMapper jsonMapper = new JacksonMcpJsonMapperSupplier().get();
        this.transport =
                HttpServletStreamableServerTransportProvider.builder()
                        .jsonMapper(jsonMapper)
                        .mcpEndpoint(MCP_ENDPOINT)
                        // Capture the APS security context on the request thread so tool handlers,
                        // which run on a different thread, execute as the authenticated user.
                        .contextExtractor(request -> ApsSecurityContext.capture())
                        .build();
        this.server =
                McpServer.sync(this.transport)
                        .serverInfo(SERVER_NAME, SERVER_VERSION)
                        .capabilities(
                                ServerCapabilities.builder()
                                        .tools(true)
                                        .resources(false, false)
                                        .build())
                        .build();
    }

    /** Register a tool with the running server. */
    public void addTool(SyncToolSpecification toolSpecification) {
        server.addTool(toolSpecification);
    }

    /** Register a reference resource with the running server. */
    public void addResource(SyncResourceSpecification resourceSpecification) {
        server.addResource(resourceSpecification);
    }

    /** The built MCP sync server. */
    public McpSyncServer server() {
        return server;
    }

    /** The Streamable HTTP transport servlet, for mounting into the APS servlet context. */
    public HttpServlet transportServlet() {
        return transport;
    }
}
