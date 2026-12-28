package com.ivan.jiraclone.controller;

import com.ivan.jiraclone.dto.AuditLogDTO;
import com.ivan.jiraclone.enums.AuditType;
import com.ivan.jiraclone.service.AuditLogService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AuditLogController {

    private static final int MAX_PAGE_SIZE = 100;

    private final AuditLogService auditLogService;

    public AuditLogController(AuditLogService auditLogService) {
        this.auditLogService = auditLogService;
    }

    /** One page of the log, newest first. */
    @GetMapping("/api/audit-logs")
    @PreAuthorize("hasRole('ADMIN')")
    public Page<AuditLogDTO> getAuditLogs(@RequestParam(defaultValue = "0") int page,
                                          @RequestParam(defaultValue = "20") int size,
                                          @RequestParam(required = false) AuditType type,
                                          @RequestParam(required = false) String search) {
        return auditLogService.getAuditLogs(type, search, PageRequest.of(
                Math.max(page, 0), Math.clamp(size, 1, MAX_PAGE_SIZE), Sort.by(Sort.Direction.DESC, "id")));
    }
}
