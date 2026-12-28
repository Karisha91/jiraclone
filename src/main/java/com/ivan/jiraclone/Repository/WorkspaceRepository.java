package com.ivan.jiraclone.Repository;


import com.ivan.jiraclone.dto.MemberSummary;
import com.ivan.jiraclone.model.Issue;
import com.ivan.jiraclone.model.User;
import com.ivan.jiraclone.model.Workspace;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.Set;

@Repository
public interface WorkspaceRepository extends JpaRepository<Workspace, Long> {


    Set<Workspace> findByOwnerOrMembers(User owner, User member);

    @Query("SELECT COUNT(DISTINCT w) FROM Workspace w LEFT JOIN w.members m WHERE w.owner = :user OR m = :user")
    int countByOwnerOrMembers(@Param("user") User user);

    /** The workspace, but only if this person owns it or is a member. */
    @Query("""
            SELECT DISTINCT w FROM Workspace w LEFT JOIN w.owner o LEFT JOIN w.members m
            WHERE w.id = :id AND (o.username = :username OR m.username = :username)
            """)
    Optional<Workspace> findByIdAndPerson(@Param("id") Long id, @Param("username") String username);

    boolean existsByOwnerId(Long userId);

    List<Workspace> findByOwnerId(Long userId);

    List<Workspace> findByDemoTrue();

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "DELETE FROM workspace_members WHERE user_id = :userId", nativeQuery = true)
    void removeFromAllWorkspaces(@Param("userId") Long userId);


}
