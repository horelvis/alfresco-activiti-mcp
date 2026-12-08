package com.activiti.extension.api;

import com.activiti.extension.bean.mcp.ApsMcpServer;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Serves the MCP Streamable HTTP endpoint at {@code /activiti-app/api/mcp}.
 *
 * <p>APS's API {@code DispatcherServlet} scans {@code com.activiti.extension.api}, so this
 * controller is registered under {@code /activiti-app/api/**} and is covered by the APS {@code
 * /api} security filter (Keycloak bearer validation). It is mapped under {@code /enterprise/**}
 * because that is the API surface APS's {@code SecurityConfiguration} authorizes for authenticated
 * users; other {@code /api/*} paths are denied with 403. The full path is therefore {@code
 * /activiti-app/api/enterprise/mcp}. Each request is delegated verbatim to the MCP SDK transport
 * servlet, which matches the endpoint by {@code requestURI.endsWith("/mcp")} and so works unchanged
 * behind the dispatcher. The transport handles GET (stream), POST (JSON-RPC) and DELETE (close).
 */
@RestController
@RequestMapping("/enterprise/mcp")
public class McpEndpointController {

    private final HttpServlet transport;

    @Autowired
    public McpEndpointController(ApsMcpServer apsMcpServer) {
        this(apsMcpServer.transportServlet());
    }

    McpEndpointController(HttpServlet transport) {
        this.transport = transport;
    }

    @RequestMapping
    public void handle(HttpServletRequest request, HttpServletResponse response) throws Exception {
        transport.service(request, response);
    }
}
