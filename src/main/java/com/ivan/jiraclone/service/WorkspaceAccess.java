package com.ivan.jiraclone.service;

import com.ivan.jiraclone.Repository.UserRepository;
import com.ivan.jiraclone.Repository.WorkspaceRepository;
import com.ivan.jiraclone.exception.ResourceNotFoundException;
import com.ivan.jiraclone.exception.UnauthorizedException;
import com.ivan.jiraclone.model.Project;
import com.ivan.jiraclone.model.User;
import com.ivan.jiraclone.model.Workspace;
import org.springframework.stereotype.Service;

import java.security.Principal;

/**
 * The one place that decides who may see and who may manage a workspace.
 * Someone from outside gets the same 404 as for a workspace that does not exist.
 * ADMIN is no way around this: an admin only sees the workspaces they belong to.
 */
@Service
public class WorkspaceAccess {

    private final WorkspaceRepository workspaceRepository;
    private final UserRepository userRepository;

    public WorkspaceAccess(WorkspaceRepository workspaceRepository, UserRepository userRepository) {
        this.workspaceRepository = workspaceRepository;
        this.userRepository = userRepository;
    }

    /** The workspace, if the person owns it or is a member. */
    public Workspace requireMember(Long workspaceId, Principal principal) {
        return workspaceRepository.findByIdAndPerson(workspaceId, principal.getName())
                .orElseThrow(() -> new ResourceNotFoundException("Workspace not found"));
    }

    public Workspace requireOwner(Long workspaceId, Principal principal) {
        Workspace workspace = requireMember(workspaceId, principal);
        if (!isOwner(workspace, principal)) {
            throw new UnauthorizedException("Only the owner of the workspace can do this");
        }
        return workspace;
    }

    /** Projects are created, changed and deleted by the workspace owner, or by an ADMIN who is a member. */
    public Workspace requireManager(Long workspaceId, Principal principal) {
        Workspace workspace = requireMember(workspaceId, principal);
        if (!isOwner(workspace, principal) && !isAdmin(principal)) {
            throw new UnauthorizedException("Only the owner of the workspace or an admin can do this");
        }
        return workspace;
    }

    public boolean canSee(Project project, Principal principal) {
        return project.getWorkspace() != null
                && workspaceRepository.findByIdAndPerson(project.getWorkspace().getId(), principal.getName()).isPresent();
    }

    public boolean isMember(Long workspaceId, User user) {
        return workspaceRepository.findByIdAndPerson(workspaceId, user.getUsername()).isPresent();
    }

    private boolean isOwner(Workspace workspace, Principal principal) {
        return workspace.getOwner() != null && workspace.getOwner().getUsername().equals(principal.getName());
    }

    private boolean isAdmin(Principal principal) {
        return userRepository.findByUsername(principal.getName())
                .map(user -> "ADMIN".equals(user.getRole()))
                .orElse(false);
    }
}
