package com.ivan.jiraclone.Repository;

import com.ivan.jiraclone.model.Comment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CommentRepository extends JpaRepository<Comment, Long> {

    /** Oldest first. The id decides between comments from the same moment, so no page skips or repeats one. */
    @Query("SELECT c FROM Comment c WHERE c.issue.id = :issueId ORDER BY c.createdAt, c.id")
    Page<Comment> findByIssueId(@Param("issueId") long issueId, Pageable pageable);

    /** Only comments in workspaces the person owns or is a member of. Oldest first. */
    @Query("""
            SELECT c FROM Comment c WHERE c.issue.project.workspace.id IN (
                SELECT w.id FROM Workspace w LEFT JOIN w.owner o LEFT JOIN w.members m
                WHERE o.username = :username OR m.username = :username)
            ORDER BY c.createdAt, c.id
            """)
    List<Comment> findVisibleTo(@Param("username") String username);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM Comment c WHERE c.issue.id = :issueId")
    void deleteByIssue(@Param("issueId") Long issueId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM Comment c WHERE c.issue.id IN (SELECT i.id FROM Issue i WHERE i.project.id = :projectId)")
    void deleteByProject(@Param("projectId") Long projectId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM Comment c WHERE c.issue.id IN (SELECT i.id FROM Issue i WHERE i.project.workspace.id = :workspaceId)")
    void deleteByWorkspace(@Param("workspaceId") Long workspaceId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE Comment c SET c.author = NULL WHERE c.author.id = :userId")
    void clearAuthor(@Param("userId") Long userId);
}
