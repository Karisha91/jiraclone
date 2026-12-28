package com.ivan.jiraclone.controller;


import com.ivan.jiraclone.dto.*;
import com.ivan.jiraclone.enums.Priority;
import com.ivan.jiraclone.enums.Status;
import com.ivan.jiraclone.service.IssueService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.security.Principal;
import java.util.List;

@RestController
@RequestMapping("/api/issues")
public class IssueController {

    private final IssueService issueService;


    public IssueController(IssueService issueService) {
        this.issueService = issueService;
    }

    @GetMapping
    public List<IssueDTO> getAllIssues(Principal principal) {
        return issueService.getAllIssues(principal);
    }

    @GetMapping("/{id}")
    public IssueDTO getIssueById(@PathVariable Long id, Principal principal) {
        return issueService.getIssueDTOById(id, principal);
    }
    @DeleteMapping("/{id}")
    public void deleteIssueById(@PathVariable Long id, Principal principal) {
        issueService.deleteIssueById(id, principal);
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'DEVELOPER')")
    @PostMapping
    public IssueDTO createIssue(@Valid @RequestBody CreateIssueRequest request, Principal principal) {

        return issueService.addIssue(request, principal);
    }
    @PreAuthorize("hasAnyRole('ADMIN', 'DEVELOPER')")
    @PutMapping("/{id}")
    public IssueDTO updateIssue(@PathVariable Long id, @Valid @RequestBody UpdateIssueRequest request, Principal principal) {
       return issueService.updateIssue(id, request, principal);
    }


    @GetMapping("/project/{projectId}")
    public Page<IssueDTO> getIssuesByProjectId(@PathVariable Long projectId,
                                               @RequestParam(defaultValue = "0") int page,
                                               @RequestParam(defaultValue = "10") int size,
                                               @RequestParam(required = false) Status status,
                                               @RequestParam(required = false) Priority priority,
                                               @RequestParam(defaultValue = "false") boolean mine,
                                               Principal principal) {
        // Without a fixed order the same issue could show up on two pages
        Pageable pageable = PageRequest.of(page, size, Sort.by("id"));
        return issueService.getIssuesByProjectId(projectId, status, priority, mine, pageable, principal);
    }

    @GetMapping("/status/{status}")
    public List<IssueDTO> getIssuesByStatus(@PathVariable Status status, Principal principal) {
        return issueService.getIssuesByStatus(status, principal);
    }

    @GetMapping("project/{projectId}/status/{status}")
    public List<IssueDTO> getIssuesByProjectIdAndStatus(@PathVariable Long projectId,@PathVariable Status status, Principal principal) {
        return issueService.getIssuesByProjectIdAndStatus(projectId, status, principal);
    }
    @GetMapping("assignee/{assigneeId}")
    public List<IssueDTO> getIssuesByAssigneeId(@PathVariable Long assigneeId, Principal principal) {
        return issueService.getIssuesByAssigneeId(assigneeId, principal);
    }
    @PreAuthorize("hasRole('DEVELOPER') or hasRole('ADMIN')")
    @PutMapping("/{id}/assign")
    public IssueDTO assignIssue(@PathVariable Long id,@RequestBody AssignRequest assignRequest, Principal principal) {
        return issueService.assignIssue(id, assignRequest.getAssigneeId(), principal);


    }
    @GetMapping("/my-assigned")
    public List<IssueDTO> getIssuesAssignedToMe(Principal principal) {
        return issueService.getIssuesAssignedToMe(principal);
    }
    @PreAuthorize("hasRole('DEVELOPER') or hasRole('ADMIN')")
    @PatchMapping("/{id}/move")
    public IssueDTO patchIssue(@PathVariable Long id, @Valid @RequestBody MoveIssueRequest request, Principal principal) {
        return issueService.moveIssue(id, request, principal);
    }

    @GetMapping("/{projectId}/board")
    public List<IssueDTO> getIssuesForBoard(@PathVariable Long projectId, Principal principal) {
        return issueService.getIssuesByProjectId(projectId, principal);
    }
}





