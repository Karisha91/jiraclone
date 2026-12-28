package com.ivan.jiraclone.service;

import com.ivan.jiraclone.Repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Deletes something together with everything that hangs on it, all or nothing.
 * It does not check permissions. The calling service does that first.
 */
@Service
@Transactional
public class DeletionService {

    private final WorkspaceRepository workspaceRepository;
    private final ProjectRepository projectRepository;
    private final IssueRepository issueRepository;
    private final CommentRepository commentRepository;
    private final NotificationRepository notificationRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final UserRepository userRepository;

    public DeletionService(WorkspaceRepository workspaceRepository, ProjectRepository projectRepository,
                           IssueRepository issueRepository, CommentRepository commentRepository,
                           NotificationRepository notificationRepository,
                           PasswordResetTokenRepository passwordResetTokenRepository, UserRepository userRepository) {
        this.workspaceRepository = workspaceRepository;
        this.projectRepository = projectRepository;
        this.issueRepository = issueRepository;
        this.commentRepository = commentRepository;
        this.notificationRepository = notificationRepository;
        this.passwordResetTokenRepository = passwordResetTokenRepository;
        this.userRepository = userRepository;
    }

    public void deleteIssue(Long id) {
        commentRepository.deleteByIssue(id);
        notificationRepository.deleteByIssue(id);
        issueRepository.deleteById(id);
    }

    public void deleteProject(Long id) {
        commentRepository.deleteByProject(id);
        notificationRepository.deleteByProject(id);
        issueRepository.deleteByProject(id);
        projectRepository.deleteById(id);
    }

    public void deleteWorkspace(Long id) {
        commentRepository.deleteByWorkspace(id);
        notificationRepository.deleteByWorkspace(id);
        issueRepository.deleteByWorkspace(id);
        projectRepository.deleteAll(projectRepository.findByWorkspaceId(id));
        workspaceRepository.deleteById(id);
    }

    /** The issues and comments the person wrote for others stay, without a name. */
    public void deleteUser(Long id) {
        commentRepository.clearAuthor(id);
        issueRepository.clearReporter(id);
        issueRepository.clearAssignee(id);
        notificationRepository.deleteByRecipient(id);
        passwordResetTokenRepository.deleteByOwner(id);
        workspaceRepository.removeFromAllWorkspaces(id);
        projectRepository.removeFromAllProjects(id);
        userRepository.deleteById(id);
    }
}
