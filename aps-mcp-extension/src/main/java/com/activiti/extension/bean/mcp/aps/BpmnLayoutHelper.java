package com.activiti.extension.bean.mcp.aps;

import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamReader;
import org.activiti.bpmn.BpmnAutoLayout;
import org.activiti.bpmn.converter.BpmnXMLConverter;
import org.activiti.bpmn.model.BpmnModel;

/**
 * Parses BPMN 2.0 XML and guarantees diagram interchange (DI) is present, generating a layout with
 * {@link BpmnAutoLayout} when the source has none, so models open cleanly in the APS modeler.
 */
public final class BpmnLayoutHelper {

    private BpmnLayoutHelper() {}

    /** Parse BPMN XML into a model, or throw {@link InvalidBpmnException}. */
    public static BpmnModel parse(String bpmnXml) {
        if (bpmnXml == null || bpmnXml.isBlank()) {
            throw new InvalidBpmnException("BPMN XML is empty");
        }
        try {
            XMLInputFactory factory = XMLInputFactory.newInstance();
            factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, Boolean.FALSE);
            factory.setProperty(XMLInputFactory.SUPPORT_DTD, Boolean.FALSE);
            XMLStreamReader reader = factory.createXMLStreamReader(new StringReader(bpmnXml));
            BpmnModel model = new BpmnXMLConverter().convertToBpmnModel(reader);
            if (model.getProcesses().isEmpty()) {
                throw new InvalidBpmnException("BPMN contains no process definition");
            }
            return model;
        } catch (InvalidBpmnException e) {
            throw e;
        } catch (Exception e) {
            throw new InvalidBpmnException(
                    "Invalid BPMN 2.0 XML: "
                            + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()),
                    e);
        }
    }

    /** Return BPMN XML that is guaranteed to carry diagram interchange shapes. */
    public static String ensureDiagramInterchange(String bpmnXml) {
        BpmnModel model = parse(bpmnXml);
        if (model.getLocationMap().isEmpty()) {
            new BpmnAutoLayout(model).execute();
        }
        return new String(new BpmnXMLConverter().convertToXML(model), StandardCharsets.UTF_8);
    }
}
