package org.myorganization.template.core.audit;

import org.myorganization.template.core.service.AuditService;
import org.myorganization.template.domain.dto.AuditLogEntry;
import org.myorganization.template.domain.enums.OperationType;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.AfterReturning;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;

/**
 * AOP aspect that intercepts service methods annotated with {@link Auditable}
 * and records audit log entries after successful execution.
 * <p>
 * Audit errors are caught and logged at ERROR level but never propagated to
 * the business operation, ensuring audit failures do not affect business logic.
 * <p>
 * This aspect is independent of entity created_at/last_modified_at fields.
 */
@Slf4j
@Aspect
@Component
public class AuditAspect {

    private final AuditService auditService;

    /**
     * {@code @Lazy} breaks the cycle created by auditing {@code ParameterService}: the aspect
     * needs {@link AuditService}, which in turn depends on {@code ParameterService}.
     */
    public AuditAspect(@Lazy AuditService auditService) {
        this.auditService = auditService;
    }

    /**
     * Intercepts methods annotated with {@link Auditable} after they return successfully
     * and records an audit log entry via the {@link AuditService}.
     *
     * @param joinPoint  the join point providing method context
     * @param auditable  the annotation instance with audit metadata
     * @param result     the method return value (used to extract entity ID)
     */
    @AfterReturning(pointcut = "@annotation(auditable)", returning = "result")
    public void afterAuditableMethod(JoinPoint joinPoint, Auditable auditable, Object result) {
        try {
            String username = extractUsername();
            String contextEntityId = AuditDetailContext.consumeEntityId();
            String entityId = contextEntityId != null
                    ? contextEntityId
                    : extractEntityId(result, joinPoint.getArgs());
            AuditDetailContext.Message contextMessage = AuditDetailContext.consumeMessage();
            String contextDetail = AuditDetailContext.consume();
            AuditLogEntry entry = buildEntry(username, auditable, entityId, contextMessage, contextDetail,
                    joinPoint.getArgs());

            auditService.log(entry);
        } catch (Exception e) {
            log.error("Failed to record audit log for method {}: {}",
                    joinPoint.getSignature().toShortString(), e.getMessage(), e);
        }
    }

    /**
     * Extracts the username from the Spring Security context.
     *
     * @return the authenticated username, or "SYSTEM" if no authentication is present
     */
    private String extractUsername() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.isAuthenticated()) {
            return authentication.getName();
        }
        return "SYSTEM";
    }

    /**
     * Extracts the entity ID from the method return value or arguments.
     * <p>
     * Strategy:
     * <ol>
     *   <li>If the return value has a getId() method, use it</li>
     *   <li>If the return value is a record with an id() accessor, use it</li>
     *   <li>If the first argument is a numeric type (Long/Integer), use it as entity ID</li>
     *   <li>If the first argument is a String, use it as entity ID</li>
     *   <li>Otherwise return null</li>
     * </ol>
     *
     * @param result the method return value
     * @param args   the method arguments
     * @return the entity ID as string, or null
     */
    private String extractEntityId(Object result, Object[] args) {
        // Try from return value (DTO records typically have id() method)
        if (result != null) {
            String id = extractIdFromObject(result);
            if (id != null) {
                return id;
            }
        }

        // Fall back to first argument (for delete operations where ID is the parameter)
        if (args != null && args.length > 0) {
            Object firstArg = args[0];
            if (firstArg instanceof Long || firstArg instanceof Integer) {
                return firstArg.toString();
            }
            if (firstArg instanceof String string) {
                return string;
            }
        }

        return null;
    }

    /**
     * Attempts to extract an ID from an object via reflection.
     * Supports both records (id() method) and entities (getId() method).
     */
    private String extractIdFromObject(Object obj) {
        // Try id() method (Java records)
        try {
            var method = obj.getClass().getMethod("id");
            Object id = method.invoke(obj);
            if (id != null) {
                return id.toString();
            }
        } catch (NoSuchMethodException e) {
            // Not a record or no id() method, try getId()
        } catch (Exception e) {
            log.debug("Could not extract id() from result: {}", e.getMessage());
        }

        // Try getId() method (JPA entities)
        try {
            var method = obj.getClass().getMethod("getId");
            Object id = method.invoke(obj);
            if (id != null) {
                return id.toString();
            }
        } catch (NoSuchMethodException e) {
            // No getId() method available
        } catch (Exception e) {
            log.debug("Could not extract getId() from result: {}", e.getMessage());
        }

        return null;
    }

    /**
     * Builds the audit entry. The detail comes, in this order, from the localized message set by
     * the audited method, from its free-text detail, or from the operation type (for DELETE, the
     * id of the deleted entity taken from the arguments).
     */
    private AuditLogEntry buildEntry(String username, Auditable auditable, String entityId,
            AuditDetailContext.Message contextMessage, String contextDetail, Object[] args) {
        if (contextMessage != null) {
            return new AuditLogEntry(username, auditable.operationType(), auditable.section(), entityId,
                    auditable.entityName(), null, contextMessage.key(), contextMessage.args());
        }
        if (contextDetail != null) {
            return new AuditLogEntry(username, auditable.operationType(), auditable.section(), entityId,
                    auditable.entityName(), contextDetail);
        }
        if (auditable.operationType() == OperationType.DELETE && args != null && args.length > 0) {
            return AuditLogEntry.ofMessage(username, auditable.operationType(), auditable.section(), entityId,
                    auditable.entityName(), "audit.entity.deleted", args[0]);
        }
        return new AuditLogEntry(username, auditable.operationType(), auditable.section(), entityId,
                auditable.entityName(), null);
    }
}
