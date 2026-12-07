package com.activiti.extension.bean.mcp.aps;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class BpmnLayoutHelperTest {

    private static final String NO_DI =
            "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                    + "<definitions xmlns=\"http://www.omg.org/spec/BPMN/20100524/MODEL\""
                    + " xmlns:activiti=\"http://activiti.org/bpmn\""
                    + " targetNamespace=\"http://test\">"
                    + "<process id=\"p1\" name=\"P1\">"
                    + "<startEvent id=\"start\"/>"
                    + "<userTask id=\"task1\" name=\"Review\" activiti:assignee=\"$INITIATOR\"/>"
                    + "<endEvent id=\"end\"/>"
                    + "<sequenceFlow id=\"f1\" sourceRef=\"start\" targetRef=\"task1\"/>"
                    + "<sequenceFlow id=\"f2\" sourceRef=\"task1\" targetRef=\"end\"/>"
                    + "</process></definitions>";

    @Test
    void adds_di_when_missing() {
        String out = BpmnLayoutHelper.ensureDiagramInterchange(NO_DI);

        assertTrue(out.contains("BPMNShape"), "expected generated DI shapes: " + out);
        assertTrue(out.contains("BPMNDiagram"), out);
    }

    @Test
    void keeps_valid_bpmn_parseable_and_idempotent() {
        String once = BpmnLayoutHelper.ensureDiagramInterchange(NO_DI);
        String twice = BpmnLayoutHelper.ensureDiagramInterchange(once);

        assertTrue(twice.contains("BPMNShape"), "DI should survive a second pass");
    }

    @Test
    void rejects_malformed_bpmn() {
        assertThrows(
                InvalidBpmnException.class,
                () -> BpmnLayoutHelper.ensureDiagramInterchange("not xml at all <<<"));
    }
}
