package com.ivan.jiraclone.enums;

import java.util.Arrays;
import java.util.List;

/** The tabs of the audit log. Each one has the actions that start with its name. */
public enum AuditType {
    PROJECT,
    ISSUE,
    COMMENT,
    ROLE;

    public List<AuditAction> actions() {
        return Arrays.stream(AuditAction.values()).filter(action -> action.name().startsWith(name() + "_")).toList();
    }
}
