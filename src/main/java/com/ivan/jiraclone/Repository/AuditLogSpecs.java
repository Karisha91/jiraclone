package com.ivan.jiraclone.Repository;

import com.ivan.jiraclone.enums.AuditAction;
import com.ivan.jiraclone.enums.AuditType;
import com.ivan.jiraclone.model.AuditLog;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** Filters for the audit log that can be combined. An empty filter lets everything through. */
public final class AuditLogSpecs {

    private AuditLogSpecs() {
    }

    public static Specification<AuditLog> ofType(AuditType type) {
        return (log, query, cb) -> type == null ? null : log.get("action").in(type.actions());
    }

    /** Looks in the user, the item, the action as people read it ("issue moved"), and the item ID. */
    public static Specification<AuditLog> contains(String search) {
        return (log, query, cb) -> {
            if (search == null || search.isBlank()) {
                return null;
            }
            String text = search.strip().toLowerCase(Locale.ROOT);
            // % and _ mean something in LIKE, but not to the person who types them
            String pattern = "%" + text.replaceAll("([\\\\%_])", "\\\\$1") + "%";
            List<Predicate> matches = new ArrayList<>();
            matches.add(cb.like(cb.lower(log.get("username")), pattern, '\\'));
            matches.add(cb.like(cb.lower(log.get("entityName")), pattern, '\\'));
            List<AuditAction> actions = Arrays.stream(AuditAction.values())
                    .filter(action -> action.name().replace('_', ' ').toLowerCase(Locale.ROOT).contains(text)).toList();
            if (!actions.isEmpty()) {
                matches.add(log.get("action").in(actions));
            }
            if (text.matches("[0-9]{1,18}")) {
                matches.add(cb.equal(log.get("entityId"), Long.valueOf(text)));
            }
            return cb.or(matches.toArray(new Predicate[0]));
        };
    }
}
