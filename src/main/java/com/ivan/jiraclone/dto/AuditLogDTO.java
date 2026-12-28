package com.ivan.jiraclone.dto;

import com.ivan.jiraclone.enums.AuditAction;

import java.time.Instant;

/** occurredAt is an exact moment, so the browser can show it in its own time zone. */
public record AuditLogDTO(Long id, String username, AuditAction action, Instant occurredAt,
                          String entityType, Long entityId, String entityName) {
}
