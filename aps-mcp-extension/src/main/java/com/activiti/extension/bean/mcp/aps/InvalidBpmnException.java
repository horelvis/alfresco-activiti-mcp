package com.activiti.extension.bean.mcp.aps;

/** Thrown when a BPMN 2.0 XML string cannot be parsed into a usable process model. */
public class InvalidBpmnException extends RuntimeException {
    public InvalidBpmnException(String message) {
        super(message);
    }

    public InvalidBpmnException(String message, Throwable cause) {
        super(message, cause);
    }
}
