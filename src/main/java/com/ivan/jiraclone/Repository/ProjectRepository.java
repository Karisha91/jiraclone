package com.ivan.jiraclone.Repository;

import com.ivan.jiraclone.model.Project;
import com.ivan.jiraclone.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ProjectRepository extends JpaRepository<Project, Long> {

    List<Project> findByWorkspaceId(Long workspaceId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "DELETE FROM project_members WHERE user_id = :userId", nativeQuery = true)
    void removeFromAllProjects(@Param("userId") Long userId);
}
