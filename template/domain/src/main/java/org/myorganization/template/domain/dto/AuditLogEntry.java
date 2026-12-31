package org.myorganization.template.domain.dto;

import java.util.Arrays;
import java.util.List;

import org.myorganization.template.domain.enums.AuditSection;
import org.myorganization.template.domain.enums.OperationType;

/**
 * Internal data carrier for creating audit log entries.
 * <p>
 * Used by the AuditAspect to pass audit information to the AuditService.
 * Not exposed via any API endpoint.
 * <p>
 * The detail is either free text ({@code detail}) or a localized message ({@code detailKey}
 * plus {@code detailArgs}) that is resolved in the language of the reader when the log is
 * read. Prefer {@link #ofMessage}; free text is kept for data that has no translation.
 *
 * @param username      user who performed the operation
 * @param operationType type of operation performed
 * @param section       section where the operation occurred
 * @param entityId      identifier of the affected entity (optional)
 * @param entityName    name/type of the affected entity
 * @param detail        free-text detail about the operation (optional, not translated)
 * @param detailKey     key of the localized detail message (optional)
 * @param detailArgs    arguments of the localized detail message (never null)
 */
public record AuditLogEntry(
        String username,
        OperationType operationType,
        AuditSection section,
        String entityId,
        String entityName,
        String detail,
        String detailKey,
        List<String> detailArgs
) {

    public AuditLogEntry {
        detailArgs = detailArgs == null ? List.of() : List.copyOf(detailArgs);
    }

    /**
     * Creates an entry with a free-text detail (no localization).
     */
    public AuditLogEntry(String username, OperationType operationType, AuditSection section,
            String entityId, String entityName, String detail) {
        this(username, operationType, section, entityId, entityName, detail, null, List.of());
    }

    /**
     * Creates an entry whose detail is a localized message resolved when the log is read.
     *
     * @param detailKey  key of the message
     * @param detailArgs message arguments; each one is stored as text ({@code null} becomes empty)
     */
    public static AuditLogEntry ofMessage(String username, OperationType operationType, AuditSection section,
            String entityId, String entityName, String detailKey, Object... detailArgs) {
        return new AuditLogEntry(username, operationType, section, entityId, entityName,
                null, detailKey, toText(detailArgs));
    }

    /**
     * Converts message arguments to the text form stored in the audit log.
     */
    public static List<String> toText(Object... args) {
        if (args == null) {
            return List.of();
        }
        return Arrays.stream(args).map(arg -> arg == null ? "" : String.valueOf(arg)).toList();
    }
}
