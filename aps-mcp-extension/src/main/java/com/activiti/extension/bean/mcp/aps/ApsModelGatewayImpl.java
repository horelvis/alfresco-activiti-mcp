package com.activiti.extension.bean.mcp.aps;

import com.activiti.domain.editor.AbstractModel;
import com.activiti.security.SecurityUtils;
import com.activiti.service.api.ModelService;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.activiti.bpmn.model.BpmnModel;

/**
 * The single adapter over APS model services. The only class that imports {@code com.activiti.*};
 * all calls run in the current request's APS {@link SecurityUtils} security context, so each
 * operation is scoped to the authenticated user.
 */
public class ApsModelGatewayImpl implements ApsModelGateway {

    private final ModelService modelService;

    public ApsModelGatewayImpl(ModelService modelService) {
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
        // FORM_JSON, APP_JSON and EDITOR_JSON are all the stored editor JSON of the model.
        String json = model.getModelEditorJson();
        return json == null ? "" : json;
    }
}
