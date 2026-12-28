package com.ivan.jiraclone.Repository;

import com.ivan.jiraclone.enums.Priority;
import com.ivan.jiraclone.enums.Status;
import com.ivan.jiraclone.model.Issue;
import com.ivan.jiraclone.model.User;
import com.ivan.jiraclone.model.Workspace;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.jpa.domain.Specification;

/** Filters for issues that can be combined. A filter with a null value lets everything through. */
public final class IssueSpecs {

    private IssueSpecs() {
    }

    public static Specification<Issue> inProject(Long projectId) {
        return (issue, query, cb) -> cb.equal(issue.get("project").get("id"), projectId);
    }

    public static Specification<Issue> hasStatus(Status status) {
        return (issue, query, cb) -> status == null ? null : cb.equal(issue.get("status"), status);
    }

    public static Specification<Issue> hasPriority(Priority priority) {
        return (issue, query, cb) -> priority == null ? null : cb.equal(issue.get("priority"), priority);
    }

    public static Specification<Issue> assignedToId(Long userId) {
        return (issue, query, cb) -> cb.equal(issue.get("assignee").get("id"), userId);
    }

    public static Specification<Issue> assignedTo(String username) {
        return (issue, query, cb) -> username == null ? null : cb.equal(issue.get("assignee").get("username"), username);
    }

    /** Only issues in workspaces the person owns or is a member of. */
    public static Specification<Issue> visibleTo(String username) {
        return (issue, query, cb) -> {
            Subquery<Long> workspaceIds = query.subquery(Long.class);
            Root<Workspace> workspace = workspaceIds.from(Workspace.class);
            Join<Workspace, User> owner = workspace.join("owner", JoinType.LEFT);
            Join<Workspace, User> member = workspace.join("members", JoinType.LEFT);
            workspaceIds.select(workspace.get("id")).where(cb.or(
                    cb.equal(owner.get("username"), username),
                    cb.equal(member.get("username"), username)));
            return issue.get("project").get("workspace").get("id").in(workspaceIds);
        };
    }
}
