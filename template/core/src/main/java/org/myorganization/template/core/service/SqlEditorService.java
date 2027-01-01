package org.myorganization.template.core.service;

import java.util.ArrayList;
import java.util.List;

import org.myorganization.template.core.config.SqlEditorProperties;
import org.myorganization.template.core.service.SqlEditorValidator.ValidatedStatement;
import org.myorganization.template.domain.dto.AuditLogEntry;
import org.myorganization.template.domain.dto.SqlExecutionResponseDTO;
import org.myorganization.template.domain.dto.SqlHistoryDTO;
import org.myorganization.template.domain.enums.AuditSection;
import org.myorganization.template.domain.enums.OperationType;
import org.myorganization.template.domain.enums.SqlExecutionStatus;
import org.myorganization.template.domain.exception.ValidationException;
import org.springframework.stereotype.Service;

import lombok.extern.slf4j.Slf4j;

/**
 * Orchestrates the execution of SQL editor scripts: length check, split, validation and
 * execution. Audit and history are written for SUCCESS, REJECTED and FAILED.
 *
 * <p>Audit is not done with {@code @Auditable} because the aspect only records successful
 * returns. Failures writing audit or history are logged and never change the response.
 * This service is intentionally not transactional: the runner owns the statements transaction.
 */
@Slf4j
@Service
public class SqlEditorService {

    static final String ENTITY_NAME = "SqlEditor";
    private static final String EMPTY_SCRIPT_MESSAGE = "The script contains no SQL statements";

    private final SqlEditorProperties properties;
    private final SqlEditorValidator validator;
    private final SqlEditorRunner runner;
    private final AuditService auditService;
    private final SqlEditorHistoryService historyService;

    public SqlEditorService(SqlEditorProperties properties, SqlEditorValidator validator,
            SqlEditorRunner runner, AuditService auditService, SqlEditorHistoryService historyService) {
        this.properties = properties;
        this.validator = validator;
        this.runner = runner;
        this.auditService = auditService;
        this.historyService = historyService;
    }

    /**
     * Executes a script.
     *
     * @param sql      the script text
     * @param username the authenticated user
     * @return the execution response (SUCCESS or FAILED)
     * @throws ValidationException if the script is too long, empty or contains a rejected
     *                             statement; nothing is executed in that case
     */
    public SqlExecutionResponseDTO execute(String sql, String username) {
        long start = System.nanoTime();
        List<ValidatedStatement> validated;
        try {
            validated = prepare(sql);
        } catch (ValidationException e) {
            recordExecution(username, sql, SqlExecutionStatus.REJECTED, elapsedMs(start));
            throw e;
        }
        SqlExecutionResponseDTO response = runner.run(validated);
        long duration = elapsedMs(start);
        recordExecution(username, sql, response.status(), duration);
        return response;
    }

    private List<ValidatedStatement> prepare(String sql) {
        if (sql != null && sql.length() > properties.getMaxScriptLength()) {
            throw new ValidationException(
                    "The script exceeds the maximum length of " + properties.getMaxScriptLength() + " characters");
        }
        List<String> parts = SqlScriptSplitter.split(sql == null ? "" : sql);
        if (parts.isEmpty()) {
            throw new ValidationException(EMPTY_SCRIPT_MESSAGE);
        }
        List<ValidatedStatement> result = new ArrayList<>(parts.size());
        for (int i = 0; i < parts.size(); i++) {
            result.add(validator.validate(parts.get(i), i + 1));
        }
        return result;
    }

    private void recordExecution(String username, String sql, SqlExecutionStatus status, long durationMs) {
        String entityId = null;
        try {
            SqlHistoryDTO entry = historyService.save(username, sql, status, durationMs);
            entityId = entry == null || entry.id() == null ? null : String.valueOf(entry.id());
        } catch (RuntimeException e) {
            log.error("Could not save SQL editor history entry", e);
        }
        try {
            auditService.log(AuditLogEntry.ofMessage(username, OperationType.EXECUTE, AuditSection.SYSTEM,
                    entityId, ENTITY_NAME, "audit.sqlEditor.execution", status, sql));
        } catch (RuntimeException e) {
            log.error("Could not write SQL editor audit entry", e);
        }
    }

    private static long elapsedMs(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000L;
    }
}
