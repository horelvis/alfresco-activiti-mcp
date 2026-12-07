package com.activiti.extension.bean.mcp.aps;

import io.modelcontextprotocol.common.McpTransportContext;
import io.modelcontextprotocol.server.McpSyncServerExchange;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * Carries the APS (Spring Security) context from the HTTP request thread into the MCP tool-handler
 * thread.
 *
 * <p>The MCP SDK runs tool handlers on a reactor scheduler thread, not the servlet thread, so APS's
 * thread-local {@code SecurityContextHolder} is empty there and {@code SecurityUtils} returns a null
 * user. {@link #capture()} runs in the transport's {@code contextExtractor} on the request thread
 * (where the context is valid) and stores it in the MCP transport context; {@link #runAs} restores
 * it around the gateway call so every tool executes as the authenticated APS user.
 */
public final class ApsSecurityContext {

    public static final String KEY = "apsSecurityContext";

    private ApsSecurityContext() {}

    /** Capture the current Spring SecurityContext into an MCP transport context (request thread). */
    public static McpTransportContext capture() {
        Map<String, Object> map = new HashMap<>();
        map.put(KEY, SecurityContextHolder.getContext());
        return McpTransportContext.create(map);
    }

    /** Run {@code body} with the captured APS security context restored on this thread. */
    public static <T> T runAs(McpSyncServerExchange exchange, Supplier<T> body) {
        SecurityContext captured =
                (exchange == null) ? null : asSecurityContext(exchange.transportContext().get(KEY));
        SecurityContext previous = SecurityContextHolder.getContext();
        try {
            if (captured != null) {
                SecurityContextHolder.setContext(captured);
            }
            return body.get();
        } finally {
            SecurityContextHolder.setContext(previous);
        }
    }

    private static SecurityContext asSecurityContext(Object o) {
        return (o instanceof SecurityContext sc) ? sc : null;
    }
}
