package com.ivan.jiraclone.service;
import com.ivan.jiraclone.Repository.IssueRepository;
import com.ivan.jiraclone.dto.CreateProjectRequest;
import com.ivan.jiraclone.dto.IssueDTO;
import com.ivan.jiraclone.enums.AuditAction;


import com.ivan.jiraclone.Repository.ProjectRepository;
import com.ivan.jiraclone.dto.ProjectDTO;
import com.ivan.jiraclone.exception.ResourceNotFoundException;
import com.ivan.jiraclone.model.Issue;
import com.ivan.jiraclone.model.Project;
import com.ivan.jiraclone.model.Workspace;
import org.springframework.stereotype.Service;

import jakarta.transaction.Transactional;
import java.security.Principal;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class ProjectService {

    private final ProjectRepository projectRepository;
    private final AuditLogService auditLogService;
    private final WorkspaceAccess workspaceAccess;
    private final IssueRepository issueRepository;
    private final DeletionService deletionService;

    public ProjectService(ProjectRepository projectRepository, AuditLogService auditLogService, WorkspaceAccess workspaceAccess,
                          IssueRepository issueRepository, DeletionService deletionService) {
        this.projectRepository = projectRepository;
        this.auditLogService = auditLogService;
        this.workspaceAccess = workspaceAccess;
        this.issueRepository = issueRepository;
        this.deletionService = deletionService;
    }

    /** The project, if the person belongs to its workspace. */
    public Project getProjectById(Long id, Principal principal) {
        return projectRepository.findById(id)
                .filter(project -> workspaceAccess.canSee(project, principal))
                .orElseThrow(() -> new ResourceNotFoundException("Project not found with id: " + id));
    }

    public List<ProjectDTO> getAllProjectsByWorkspaceId(Long workspaceId, Principal principal) {
        workspaceAccess.requireMember(workspaceId, principal);
        List<Project> projects = projectRepository.findByWorkspaceId(workspaceId);
        return projects.stream().map(this::convertToDTO).collect(Collectors.toList());
    }

    public ProjectDTO createProject(CreateProjectRequest request, Principal principal) {
        Project project = new Project();
        Workspace workspace = workspaceAccess.requireManager(request.getWorkspaceId(), principal);
        project.setName(request.getProjectName());
        project.setDescription(request.getDescription());
        project.setWorkspace(workspace);
        Project saved = projectRepository.save(project);
        auditLogService.logAction(principal.getName(), AuditAction.PROJECT_CREATED, "Project", saved.getId(), saved.getName());
        return convertToDTO(saved);
    }

    public ProjectDTO updateProject(Long id, CreateProjectRequest request, Principal principal) {
        Project existingProject = getProjectById(id, principal);
        workspaceAccess.requireManager(existingProject.getWorkspace().getId(), principal);
        existingProject.setName(request.getProjectName());
        existingProject.setDescription(request.getDescription());
        Project updated = projectRepository.save(existingProject);
        auditLogService.logAction(principal.getName(), AuditAction.PROJECT_UPDATED, "Project", existingProject.getId(), existingProject.getName());
        return convertToDTO(updated);
    }

    @Transactional
    public void deleteProject(Long id, Principal principal) {
        Project existingProject = getProjectById(id, principal);
        workspaceAccess.requireManager(existingProject.getWorkspace().getId(), principal);
        auditLogService.logAction(principal.getName(), AuditAction.PROJECT_DELETED, "Project", id, existingProject.getName());
        deletionService.deleteProject(id);

    }

    public ProjectDTO convertToDTO(Project project) {
        ProjectDTO projectDTO = new ProjectDTO();
        projectDTO.setId(project.getId());
        projectDTO.setProjectName(project.getName());
        projectDTO.setDescription(project.getDescription());
        projectDTO.setWorkspaceId(project.getWorkspace().getId());
        projectDTO.setIssues(issueRepository.findByProjectId(project.getId()).stream().map((this::convertIssueToDTO)).collect(Collectors.toList()));
        return projectDTO;
    }


    private IssueDTO convertIssueToDTO(Issue issue) {
        IssueDTO dto = new IssueDTO();
        dto.setId(issue.getId());
        dto.setTitle(issue.getTitle());
        dto.setStatus(issue.getStatus());
        dto.setPriority(issue.getPriority());
        return dto;
    }
}
