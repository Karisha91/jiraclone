package com.ivan.jiraclone.service;


import com.ivan.jiraclone.Repository.IssueRepository;
import com.ivan.jiraclone.dto.CreateIssueRequest;
import com.ivan.jiraclone.dto.IssueDTO;
import com.ivan.jiraclone.dto.MoveIssueRequest;
import com.ivan.jiraclone.dto.UpdateIssueRequest;
import com.ivan.jiraclone.enums.Priority;
import com.ivan.jiraclone.enums.Status;
import com.ivan.jiraclone.exception.BadRequestException;
import com.ivan.jiraclone.exception.ResourceNotFoundException;
import com.ivan.jiraclone.model.Issue;
import com.ivan.jiraclone.model.User;
import jakarta.transaction.Transactional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import com.ivan.jiraclone.enums.AuditAction;

import java.security.Principal;
import java.util.List;
import java.util.stream.Collectors;

import static com.ivan.jiraclone.Repository.IssueSpecs.*;

@Service
public class IssueService {

    private final IssueRepository issueRepository;
    private final NotificationService notificationService;
    private final UserService userService;
    private final AuditLogService auditLogService;
    private final ProjectService projectService;
    private final JavaMailSender javaMailSender;
    private final WorkspaceAccess workspaceAccess;
    private final DeletionService deletionService;

    public IssueService(IssueRepository issueRepository, NotificationService notificationService, UserService userService,
                        AuditLogService auditLogService, ProjectService projectService, JavaMailSender javaMailSender,
                        WorkspaceAccess workspaceAccess, DeletionService deletionService) {
        this.issueRepository = issueRepository;
        this.notificationService = notificationService;
        this.userService = userService;
        this.auditLogService = auditLogService;
        this.projectService = projectService;
        this.javaMailSender = javaMailSender;
        this.workspaceAccess = workspaceAccess;
        this.deletionService = deletionService;
    }

    @Transactional
    public IssueDTO addIssue(CreateIssueRequest request, Principal principal) {
        Issue issue = new Issue();
        issue.setTitle(request.getTitle());
        issue.setDescription(request.getDescription());
        issue.setStatus(request.getStatus());
        issue.setPriority(request.getPriority());
        issue.setReporter(userService.findByUsername(principal.getName()));
        issue.setProject(projectService.getProjectById(request.getProjectId(), principal));
        issue.setPosition(issueRepository.findLastPosition(request.getProjectId(), request.getStatus()).orElse(0.0) + 1000);
        Issue saved = issueRepository.save(issue);
        auditLogService.logAction(principal.getName(), AuditAction.ISSUE_CREATED, "Issue", saved.getId(), saved.getTitle());
        return convertToDTO(issue);
    }

    public List<IssueDTO> getAllIssues(Principal principal) {
        return toDTOs(issueRepository.findAll(visibleTo(principal.getName())));
    }

    /** The issue, if the person belongs to its workspace. Every read and change of an issue starts here. */
    public Issue getIssueById(Long id, Principal principal) {
        return issueRepository.findById(id)
                .filter(issue -> workspaceAccess.canSee(issue.getProject(), principal))
                .orElseThrow(() ->  new ResourceNotFoundException("Issue not found with id: " + id));
    }

    public IssueDTO getIssueDTOById(Long id, Principal principal) {
        return convertToDTO(getIssueById(id, principal));
    }

    @Transactional
    public void deleteIssueById(Long id, Principal principal) {
        Issue issue = getIssueById(id, principal);
        workspaceAccess.requireManager(issue.getProject().getWorkspace().getId(), principal);
        auditLogService.logAction(principal.getName(), AuditAction.ISSUE_DELETED, "Issue", issue.getId(), issue.getTitle());
        deletionService.deleteIssue(id);
    }
    @Transactional
    public IssueDTO updateIssue(Long id, UpdateIssueRequest request, Principal principal) {
        Issue existing = getIssueById(id, principal);
        existing.setTitle(request.getTitle());
        existing.setDescription(request.getDescription());
        existing.setPriority(request.getPriority());
        existing.setStatus(request.getStatus());


        issueRepository.save(existing);
        auditLogService.logAction(principal.getName(), AuditAction.ISSUE_UPDATED, "Issue", existing.getId(), existing.getTitle());

        return convertToDTO(existing);
    }

    public IssueDTO convertToDTO(Issue issue) {
        IssueDTO dto = new IssueDTO();
        dto.setId(issue.getId());
        dto.setProjectName(issue.getProject().getName());
        dto.setReporterUsername(issue.getReporter() != null ? issue.getReporter().getUsername() : null);
        dto.setAssigneeUsername(issue.getAssignee() != null ? issue.getAssignee().getUsername() : null);
        dto.setTitle(issue.getTitle());
        dto.setDescription(issue.getDescription());
        dto.setPriority(issue.getPriority());
        dto.setStatus(issue.getStatus());
        dto.setProjectId(issue.getProject().getId());
        dto.setAssigneeAvatarUrl(issue.getAssignee() != null ? issue.getAssignee().getAvatarUrl() : null);
        dto.setReporterAvatarUrl(issue.getReporter() != null ? issue.getReporter().getAvatarUrl() : null);
        dto.setWorkspaceId(issue.getProject().getWorkspace().getId());
        dto.setPosition(issue.getPosition());


        return dto;
    }

    private List<IssueDTO> toDTOs(List<Issue> issues) {
        return issues.stream().map(this::convertToDTO).collect(Collectors.toList());
    }

    public List<IssueDTO> getIssuesByProjectId(Long projectId, Principal principal) {
        projectService.getProjectById(projectId, principal);
        return toDTOs(issueRepository.findByProjectId(projectId));
    }

    /** One page of a project's issues. A filter that is null is not used. */
    public Page<IssueDTO> getIssuesByProjectId(Long projectId, Status status, Priority priority, boolean mine,
                                               Pageable pageable, Principal principal) {
        projectService.getProjectById(projectId, principal);
        return issueRepository.findAll(inProject(projectId)
                .and(hasStatus(status))
                .and(hasPriority(priority))
                .and(assignedTo(mine ? principal.getName() : null)), pageable)
                .map(this::convertToDTO);
    }

    public List<IssueDTO> getIssuesByStatus(Status status, Principal principal) {
        return toDTOs(issueRepository.findAll(visibleTo(principal.getName()).and(hasStatus(status))));
    }

    public List<IssueDTO> getIssuesByProjectIdAndStatus(Long projectId, Status status, Principal principal) {
        projectService.getProjectById(projectId, principal);
        return toDTOs(issueRepository.findAll(inProject(projectId).and(hasStatus(status))));
    }

    public List<IssueDTO> getIssuesByAssigneeId(Long assigneeId, Principal principal) {
        return toDTOs(issueRepository.findAll(visibleTo(principal.getName()).and(assignedToId(assigneeId))));
    }

    public IssueDTO assignIssue(Long id, Long assigneeId,Principal principal) {
        Issue issue = getIssueById(id, principal);
        User user = userService.getUserById(assigneeId);
        if (!workspaceAccess.isMember(issue.getProject().getWorkspace().getId(), user)) {
            throw new BadRequestException("Only members of the workspace can be assigned");
        }
        issue.setAssignee(user);
        Issue saved = issueRepository.save(issue);
        notificationService.sendNotification(
                assigneeId,
                "You have been assigned to: " + issue.getTitle(), id
        ,null);
        if (!user.isDemo()) { // the people in the demo have no real address
            sendAssignmentEmail(user, issue);
        }
        auditLogService.logAction(principal.getName(), AuditAction.ISSUE_ASSIGNED, "Issue", issue.getId(), issue.getTitle());
        return convertToDTO(saved);

    }

    private void sendAssignmentEmail(User user, Issue issue) {
        SimpleMailMessage mailMessage = new SimpleMailMessage();
        mailMessage.setTo(user.getEmail());
        mailMessage.setSubject("Assigned to: " + issue.getTitle());
        mailMessage.setText("You have been assigned to: " + issue.getTitle());
        try {
            javaMailSender.send(mailMessage);
        } catch (Exception e) {
            System.err.println("Failed to send assignment email: " + e.getMessage());
        }
    }

    public List<IssueDTO> getIssuesAssignedToMe(Principal principal) {
        return toDTOs(issueRepository.findAll(visibleTo(principal.getName()).and(assignedTo(principal.getName()))));
    }

    public List<IssueDTO> getAllIssuesByWorkspaceId(long workspaceId, Principal principal) {
        workspaceAccess.requireMember(workspaceId, principal);
        return toDTOs(issueRepository.findByWorkspaceId(workspaceId));
    }

    public IssueDTO moveIssue(Long id, MoveIssueRequest request, Principal principal) {
        Issue issue = getIssueById(id, principal);
        issue.setStatus(request.getStatus());
        issue.setPosition(request.getPosition());
        Issue saved = issueRepository.save(issue);
        auditLogService.logAction(principal.getName(), AuditAction.ISSUE_MOVED, "Issue", issue.getId(), issue.getTitle());
        return convertToDTO(saved);
    }
}