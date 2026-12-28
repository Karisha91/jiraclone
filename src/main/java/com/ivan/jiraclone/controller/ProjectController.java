
package com.ivan.jiraclone.controller;


import com.ivan.jiraclone.dto.CreateProjectRequest;
import com.ivan.jiraclone.dto.ProjectDTO;
import com.ivan.jiraclone.service.ProjectService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.List;

/** ProjectService checks who may do what: see WorkspaceAccess. */
@RestController
@RequestMapping("/api/projects")
public class ProjectController {

    private final ProjectService projectService;

    public ProjectController(ProjectService projectService) {
        this.projectService = projectService;

    }
    @GetMapping("/{projectId}")
    public ProjectDTO getProjectDTOById(@PathVariable long projectId, Principal principal) {
        return projectService.convertToDTO(projectService.getProjectById(projectId, principal));
    }



    @DeleteMapping("/{id}")
    public void deleteProjectById(@PathVariable Long id, Principal principal) {
        projectService.deleteProject(id, principal);
    }

    @PostMapping
    public ProjectDTO createProject(@Valid @RequestBody CreateProjectRequest request, Principal principal) {
        return projectService.createProject(request, principal);
    }

    @PutMapping("/{id}")
    public ProjectDTO updateProject(@PathVariable Long id, @Valid @RequestBody CreateProjectRequest request, Principal principal) {
        return projectService.updateProject(id, request, principal);
    }



}
