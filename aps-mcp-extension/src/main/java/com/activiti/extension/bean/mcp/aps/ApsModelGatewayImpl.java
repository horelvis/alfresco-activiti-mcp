package com.activiti.extension.bean.mcp.aps;

import com.activiti.domain.editor.AbstractModel;
import com.activiti.domain.editor.AppModelDefinition;
import com.activiti.domain.editor.Model;
import com.activiti.editor.json.converter.BpmnJsonConverter;
import com.activiti.model.editor.AppDefinition;
import com.activiti.model.editor.AppDefinitionPublishRepresentation;
import com.activiti.model.editor.AppDefinitionRepresentation;
import com.activiti.model.editor.AppDefinitionSaveRepresentation;
import com.activiti.model.editor.AppDefinitionUpdateResultRepresentation;
import com.activiti.model.editor.ModelRepresentation;
import com.activiti.model.runtime.RuntimeAppDefinitionSaveRepresentation;
import com.activiti.security.SecurityUtils;
import com.activiti.service.editor.AlfrescoAppDefinitionService;
import com.activiti.service.editor.ModelInternalService;
import com.activiti.service.runtime.AlfrescoRuntimeAppDefinitionService;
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
    private final AlfrescoAppDefinitionService appDefinitionService;
    private final AlfrescoRuntimeAppDefinitionService runtimeAppDefinitionService;

    public ApsModelGatewayImpl(
            ModelInternalService modelService,
            AlfrescoAppDefinitionService appDefinitionService,
            AlfrescoRuntimeAppDefinitionService runtimeAppDefinitionService) {
        this.modelService = modelService;
        this.appDefinitionService = appDefinitionService;
        this.runtimeAppDefinitionService = runtimeAppDefinitionService;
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

    @Override
    public ModelSummary createAppDefinition(
            String name, String description, String icon, String theme, List<Long> processModelIds) {
        List<AppModelDefinition> models = toModelDefinitions(processModelIds);
        ModelRepresentation rep = new ModelRepresentation();
        rep.setName(name);
        rep.setDescription(description);
        rep.setModelType(ModelKind.APP.apsModelType());
        Model app = modelService.createModel(rep, "{}", SecurityUtils.getCurrentUserObject());
        AppDefinitionSaveRepresentation save =
                buildSave(app.getId(), name, description, icon, theme, models);
        AppDefinitionUpdateResultRepresentation result =
                appDefinitionService.updateAppDefinition(app.getId(), save);
        if (result.isError()) {
            throw new IllegalStateException(errorMessage(result));
        }
        return appSummary(app.getId(), name, versionOf(result, app.getVersion()));
    }

    @Override
    public ModelSummary updateAppDefinition(
            long id, String name, String description, List<Long> processModelIds) {
        AppDefinitionRepresentation current = appDefinitionService.getAppDefinition(id);
        if (current == null) {
            throw new IllegalArgumentException("No app definition with id " + id);
        }
        String newName = (name != null) ? name : current.getName();
        String newDescription = (description != null) ? description : current.getDescription();
        AppDefinition currentDef = current.getDefinition();
        List<AppModelDefinition> models =
                (processModelIds != null)
                        ? toModelDefinitions(processModelIds)
                        : (currentDef != null ? currentDef.getModels() : Collections.emptyList());
        String theme = (currentDef != null) ? currentDef.getTheme() : null;
        String icon = (currentDef != null) ? currentDef.getIcon() : null;
        AppDefinitionSaveRepresentation save =
                buildSave(id, newName, newDescription, icon, theme, models);
        AppDefinitionUpdateResultRepresentation result =
                appDefinitionService.updateAppDefinition(id, save);
        if (result.isError()) {
            throw new IllegalStateException(errorMessage(result));
        }
        return appSummary(id, newName, versionOf(result, current.getVersion()));
    }

    @Override
    public PublishResult publishAppDefinition(long id, String comment, boolean deployToUser) {
        AppDefinitionPublishRepresentation publish =
                new AppDefinitionPublishRepresentation(comment, Boolean.FALSE);
        AppDefinitionUpdateResultRepresentation result =
                appDefinitionService.publishAppDefinition(id, publish);
        if (result.isError()) {
            // Fail before any deploy so a bad publish never leaves a half-deployed app.
            throw new IllegalStateException(errorMessage(result));
        }
        boolean deployed = false;
        if (deployToUser) {
            AppDefinitionRepresentation app = appDefinitionService.getAppDefinition(id);
            com.activiti.model.runtime.AppDefinitionRepresentation runtimeApp =
                    new com.activiti.model.runtime.AppDefinitionRepresentation();
            // deployAppDefinitions resolves the deployable app by getId(), which is the app
            // definition model id.
            runtimeApp.setId(id);
            runtimeApp.setModelId(id);
            runtimeApp.setName(app != null ? app.getName() : null);
            RuntimeAppDefinitionSaveRepresentation runtimeSave =
                    new RuntimeAppDefinitionSaveRepresentation();
            runtimeSave.setAppDefinitions(List.of(runtimeApp));
            runtimeAppDefinitionService.deployAppDefinitions(runtimeSave);
            deployed = true;
        }
        String message = (result.getMessage() != null) ? result.getMessage() : "published";
        return new PublishResult(id, deployed, message);
    }

    private List<AppModelDefinition> toModelDefinitions(List<Long> processModelIds) {
        List<AppModelDefinition> models = new ArrayList<>();
        for (Long modelId : processModelIds) {
            AbstractModel model = modelService.getModel(modelId);
            if (model == null) {
                throw new IllegalArgumentException("No model with id " + modelId);
            }
            AppModelDefinition definition = new AppModelDefinition();
            definition.setId(model.getId());
            definition.setName(model.getName());
            definition.setVersion(model.getVersion());
            definition.setModelType(model.getModelType());
            models.add(definition);
        }
        return models;
    }

    private static AppDefinitionSaveRepresentation buildSave(
            long appId,
            String name,
            String description,
            String icon,
            String theme,
            List<AppModelDefinition> models) {
        AppDefinitionRepresentation representation = new AppDefinitionRepresentation();
        representation.setId(appId);
        representation.setName(name);
        representation.setDescription(description);
        AppDefinition definition = new AppDefinition();
        definition.setModels(models);
        definition.setTheme(theme);
        definition.setIcon(icon);
        representation.setDefinition(definition);
        AppDefinitionSaveRepresentation save = new AppDefinitionSaveRepresentation();
        save.setAppDefinition(representation);
        save.setPublish(false);
        save.setForce(Boolean.FALSE);
        return save;
    }

    private static int versionOf(AppDefinitionUpdateResultRepresentation result, int fallback) {
        if (result.getAppDefinition() != null && result.getAppDefinition().getVersion() != null) {
            return result.getAppDefinition().getVersion();
        }
        return fallback;
    }

    private static String errorMessage(AppDefinitionUpdateResultRepresentation result) {
        if (result.getErrorDescription() != null) {
            return result.getErrorDescription();
        }
        return (result.getMessage() != null) ? result.getMessage() : "app definition error";
    }

    private static ModelSummary appSummary(long id, String name, int version) {
        return new ModelSummary(id, name, ModelKind.APP, version);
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
