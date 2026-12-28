package com.ivan.jiraclone.dto;


import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.time.Instant;

@Data
public class NotificationDTO {

    private Long id;
    private String message;
    private Long issueId;
    private Long workspaceId;

    @JsonProperty("isRead")
    private boolean read;

    /** An exact moment, so the browser can show it in its own time zone. */
    private Instant createdAt;

    public NotificationDTO(Long id, String message, Long workspaceId, Long issueId, boolean read, Instant createdAt) {
        this.id = id;
        this.message = message;
        this.workspaceId = workspaceId;
        this.issueId = issueId;
        this.read = read;
        this.createdAt = createdAt;
    }
}
