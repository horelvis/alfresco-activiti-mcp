package com.activiti.extension.bean.mcp.aps;

import java.util.List;

/**
 * Port over APS model services. The only seam MCP tools depend on; its sole adapter {@link
 * ApsModelGatewayImpl} is the only code touching {@code com.activiti.*}.
 */
public interface ApsModelGateway {

    /**
     * List models visible to the current APS user.
     *
     * @param kind restrict to one kind, or {@code null} for all exposed kinds
     * @param nameFilter case-insensitive substring filter on the name, or {@code null}
     */
    List<ModelSummary> listModels(ModelKind kind, String nameFilter);

    /** Return a model's definition in the requested format. */
    String getModelDefinition(long id, ModelFormat format);
}
