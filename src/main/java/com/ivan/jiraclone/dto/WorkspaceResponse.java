package com.ivan.jiraclone.dto;

import lombok.Data;

import java.time.Instant;
import java.util.List;
@Data
public class WorkspaceResponse {

    private Long id;
    private String name;
    private String description;
    private Instant createdAt;
    private OwnerSummary owner;
    private List<MemberSummary> members;
    private List<ProjectSummary> projects;

}
