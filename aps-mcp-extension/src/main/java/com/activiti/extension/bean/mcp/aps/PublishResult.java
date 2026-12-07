package com.activiti.extension.bean.mcp.aps;

/** Outcome of publishing an app definition. */
public record PublishResult(long appId, boolean deployed, String message) {}
