package com.ivan.jiraclone.service;

import com.ivan.jiraclone.Repository.AuditLogRepository;
import com.ivan.jiraclone.dto.AuditLogDTO;
import com.ivan.jiraclone.enums.AuditAction;
import com.ivan.jiraclone.enums.AuditType;
import com.ivan.jiraclone.model.AuditLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

import static com.ivan.jiraclone.Repository.AuditLogSpecs.contains;
import static com.ivan.jiraclone.Repository.AuditLogSpecs.ofType;

@Service
public class AuditLogService {

    private AuditLogRepository auditLogRepository;


    public AuditLogService(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }



    public AuditLog logAction(String username, AuditAction action, String entityType, Long entityId, String entityName) {
        AuditLog auditLog = new AuditLog();
        auditLog.setUsername(username);
        auditLog.setAction(action);
        auditLog.setEntityType(entityType);
        auditLog.setEntityId(entityId);
        auditLog.setEntityName(entityName);
        auditLog.setOccurredAt(LocalDateTime.now());
        return auditLogRepository.save(auditLog);
    }

    /** One page of the log. A filter that is null is not used. */
    public Page<AuditLogDTO> getAuditLogs(AuditType type, String search, Pageable pageable) {
        return auditLogRepository.findAll(ofType(type).and(contains(search)), pageable)
                .map(log -> new AuditLogDTO(log.getId(), log.getUsername(), log.getAction(), ServerTime.toInstant(log.getOccurredAt()),
                        log.getEntityType(), log.getEntityId(), log.getEntityName()));
    }
}

