package com.activiti.extension.bean.mcp.aps;

/** The kinds of APS model the extension exposes. */
public enum ModelKind {
    PROCESS(0),
    FORM(2),
    APP(3);

    private final int apsModelType;

    ModelKind(int apsModelType) {
        this.apsModelType = apsModelType;
    }

    /** The APS {@code AbstractModel.MODEL_TYPE_*} int for this kind. */
    public int apsModelType() {
        return apsModelType;
    }

    /** Map an APS model-type int back to a kind, or {@code null} if unmapped. */
    public static ModelKind fromApsModelType(int type) {
        for (ModelKind k : values()) {
            if (k.apsModelType == type) {
                return k;
            }
        }
        return null;
    }
}
