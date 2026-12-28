package com.ivan.jiraclone.Repository;

import com.ivan.jiraclone.enums.Status;
import com.ivan.jiraclone.model.Issue;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface IssueRepository extends JpaRepository<Issue, Long>, JpaSpecificationExecutor<Issue> {

    List<Issue> findByProjectId(Long projectId);

    @Query("SELECT i FROM Issue i JOIN i.project p WHERE p.workspace.id = :workspaceId")
    List<Issue> findByWorkspaceId(@Param("workspaceId") long workspaceId);

    /** The position of the last card in a board column. Empty if the column has no cards. */
    @Query("SELECT MAX(i.position) FROM Issue i WHERE i.project.id = :projectId AND i.status = :status")
    Optional<Double> findLastPosition(@Param("projectId") Long projectId, @Param("status") Status status);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM Issue i WHERE i.project.id = :projectId")
    void deleteByProject(@Param("projectId") Long projectId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM Issue i WHERE i.project.id IN (SELECT p.id FROM Project p WHERE p.workspace.id = :workspaceId)")
    void deleteByWorkspace(@Param("workspaceId") Long workspaceId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE Issue i SET i.reporter = NULL WHERE i.reporter.id = :userId")
    void clearReporter(@Param("userId") Long userId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE Issue i SET i.assignee = NULL WHERE i.assignee.id = :userId")
    void clearAssignee(@Param("userId") Long userId);
}
