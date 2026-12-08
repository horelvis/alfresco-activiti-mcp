package com.activiti.extension.bean.mcp.aps;

/** A lightweight view of an APS model for listings. */
public record ModelSummary(long id, String name, ModelKind kind, int version) {}
