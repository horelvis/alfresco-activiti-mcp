package com.activiti.extension.bean.mcp.aps;

import com.activiti.domain.editor.AbstractModel;
import com.activiti.domain.editor.Model;
import com.activiti.editor.json.converter.BpmnJsonConverter;
import com.activiti.model.editor.ModelRepresentation;
import com.activiti.security.SecurityUtils;
import com.activiti.service.editor.ModelInternalService;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import org.activiti.bpmn.model.BpmnModel;

/**
 * The single adapter over APS model services. The only class that imports {@code com.activiti.*}
 * and {@code org.activiti.*}; all calls run in the current request's APS {@link SecurityUtils}
 * security context, so each operation is scoped to the authenticated user.
 */
public class ApsModelGatewayImpl implements ApsModelGateway {

    private final ModelInternalService modelService;

    public ApsModelGatewayImpl(ModelInternalService modelService) {
        this.modelService = modelService;
    }

    @Override
    public List<ModelSummary> listModels(ModelKind kind, String nameFilter) {
        ModelKind[] kinds = (kind == null) ? ModelKind.values() : new ModelKind[] {kind};
        String needle = (nameFilter == null) ? null : nameFilter.toLowerCase(Locale.ROOT);
        List<ModelSummary> result = new ArrayList<>();
        for (ModelKind k : kinds) {
            List<AbstractModel> models =
                    modelService.getModelsByModelTypeAndReferenceId(k.apsModelType(), null);
            if (models == null) {
                continue;
            }
            for (AbstractModel m : models) {
                String name = m.getName() == null ? "" : m.getName();
                if (needle != null && !name.toLowerCase(Locale.ROOT).contains(needle)) {
                    continue;
                }
                result.add(new ModelSummary(m.getId(), name, k, m.getVersion()));
            }
        }
        return result;
    }

    @Override
    public String getModelDefinition(long id, ModelFormat format) {
        AbstractModel model = modelService.getModel(id);
        if (model == null) {
            throw new IllegalArgumentException("No model with id " + id);
        }
        if (format == ModelFormat.BPMN) {
            BpmnModel bpmn = modelService.getBpmnModel(model, SecurityUtils.getCurrentUserObject(), false);
            return new String(modelService.getBpmnXML(bpmn), StandardCharsets.UTF_8);
        }
        String json = model.getModelEditorJson();
        return json == null ? "" : json;
    }

    @Override
    public ModelSummary createProcessModel(
            String name, String key, String description, String bpmnXml) {
        BpmnModel bpmn = BpmnLayoutHelper.parse(bpmnXml);
        if (key != null && !key.isBlank() && bpmn.getMainProcess() != null) {
            bpmn.getMainProcess().setId(key);
        }
        String editorJson = toEditorJson(bpmn);
        ModelRepresentation rep = new ModelRepresentation();
        rep.setName(name);
        rep.setDescription(description);
        rep.setModelType(ModelKind.PROCESS.apsModelType());
        Model created =
                modelService.createModel(rep, editorJson, SecurityUtils.getCurrentUserObject());
        return summary(created);
    }

    @Override
    public ModelSummary updateProcessModel(long id, String bpmnXml, String comment) {
        AbstractModel existing = modelService.getModel(id);
        if (existing == null) {
            throw new IllegalArgumentException("No model with id " + id);
        }
        BpmnModel bpmn = BpmnLayoutHelper.parse(bpmnXml);
        String editorJson = toEditorJson(bpmn);
        Model saved =
                modelService.saveModel(
                        id,
                        existing.getName(),
                        existing.getDescription(),
                        editorJson,
                        true,
                        comment,
                        SecurityUtils.getCurrentUserObject());
        return summary(saved);
    }

    @Override
    public ModelSummary createFormModel(String name, String description, String formJson) {
        ModelRepresentation rep = new ModelRepresentation();
        rep.setName(name);
        rep.setDescription(description);
        rep.setModelType(ModelKind.FORM.apsModelType());
        Model created =
                modelService.createModel(rep, formJson, SecurityUtils.getCurrentUserObject());
        return formSummary(created);
    }

    @Override
    public ModelSummary updateFormModel(long id, String formJson, String comment) {
        AbstractModel existing = modelService.getModel(id);
        if (existing == null) {
            throw new IllegalArgumentException("No model with id " + id);
        }
        Model saved =
                modelService.saveModel(
                        id,
                        existing.getName(),
                        existing.getDescription(),
                        formJson,
                        true,
                        comment,
                        SecurityUtils.getCurrentUserObject());
        return formSummary(saved);
    }

    private static ModelSummary formSummary(Model model) {
        return new ModelSummary(model.getId(), model.getName(), ModelKind.FORM, model.getVersion());
    }

    private static String toEditorJson(BpmnModel bpmn) {
        ObjectNode json = new BpmnJsonConverter().convertToJson(bpmn, Collections.emptyList());
        return json.toString();
    }

    private static ModelSummary summary(Model model) {
        return new ModelSummary(
                model.getId(), model.getName(), ModelKind.PROCESS, model.getVersion());
    }
}
