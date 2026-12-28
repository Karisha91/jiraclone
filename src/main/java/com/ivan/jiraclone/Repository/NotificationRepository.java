package com.ivan.jiraclone.Repository;

import com.ivan.jiraclone.model.Notification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface NotificationRepository extends JpaRepository<Notification, Long> {

    List<Notification> findByUserUsername(String username);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM Notification n WHERE n.issue.id = :issueId")
    void deleteByIssue(@Param("issueId") Long issueId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM Notification n WHERE n.issue.id IN (SELECT i.id FROM Issue i WHERE i.project.id = :projectId)")
    void deleteByProject(@Param("projectId") Long projectId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            DELETE FROM Notification n WHERE n.workspace.id = :workspaceId
                OR n.issue.id IN (SELECT i.id FROM Issue i WHERE i.project.workspace.id = :workspaceId)
            """)
    void deleteByWorkspace(@Param("workspaceId") Long workspaceId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM Notification n WHERE n.user.id = :userId")
    void deleteByRecipient(@Param("userId") Long userId);
}
