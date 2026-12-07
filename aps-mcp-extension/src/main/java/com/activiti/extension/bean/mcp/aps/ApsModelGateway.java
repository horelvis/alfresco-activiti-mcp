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

    /**
     * Create a process model from BPMN 2.0 XML.
     *
     * @param name model name
     * @param key process key (BPMN main process id), or {@code null} to keep the XML's own id
     * @param description optional description
     * @param bpmnXml BPMN 2.0 XML (diagram interchange already ensured by the caller)
     */
    default ModelSummary createProcessModel(
            String name, String key, String description, String bpmnXml) {
        throw new UnsupportedOperationException("not implemented");
    }

    /** Save a new version of a process model from BPMN 2.0 XML. */
    default ModelSummary updateProcessModel(long id, String bpmnXml, String comment) {
        throw new UnsupportedOperationException("not implemented");
    }

    /** Create a form model from a form-definition JSON string. */
    default ModelSummary createFormModel(String name, String description, String formJson) {
        throw new UnsupportedOperationException("not implemented");
    }

    /** Save a new version of a form model from a form-definition JSON string. */
    default ModelSummary updateFormModel(long id, String formJson, String comment) {
        throw new UnsupportedOperationException("not implemented");
    }

    /** Create an app definition referencing the given process models. */
    default ModelSummary createAppDefinition(
            String name,
            String description,
            String icon,
            String theme,
            java.util.List<Long> processModelIds) {
        throw new UnsupportedOperationException("not implemented");
    }

    /**
     * Update an app definition. {@code null} name/description leaves the field unchanged; {@code
     * null} processModelIds leaves the model list unchanged.
     */
    default ModelSummary updateAppDefinition(
            long id, String name, String description, java.util.List<Long> processModelIds) {
        throw new UnsupportedOperationException("not implemented");
    }

    /** Publish an app definition, optionally deploying it to the current user's landing page. */
    default PublishResult publishAppDefinition(long id, String comment, boolean deployToUser) {
        throw new UnsupportedOperationException("not implemented");
    }
}
