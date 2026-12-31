package org.myorganization.template.core.service;

import java.util.Locale;
import org.myorganization.template.core.audit.AuditMessages;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.myorganization.template.core.config.SqlEditorProperties;
import org.myorganization.template.core.service.SqlEditorValidator.ValidatedStatement;
import org.myorganization.template.domain.dto.AuditLogEntry;
import org.myorganization.template.domain.dto.SqlExecutionResponseDTO;
import org.myorganization.template.domain.dto.SqlHistoryDTO;
import org.myorganization.template.domain.enums.AuditSection;
import org.myorganization.template.domain.enums.OperationType;
import org.myorganization.template.domain.enums.SqlExecutionStatus;
import org.myorganization.template.domain.enums.SqlStatementType;
import org.myorganization.template.domain.exception.ValidationException;

@ExtendWith(MockitoExtension.class)
class SqlEditorServiceTest {

    private static final String USER = "admin";

    @Mock
    private SqlEditorValidator validator;
    @Mock
    private SqlEditorRunner runner;
    @Mock
    private AuditService auditService;
    @Mock
    private SqlEditorHistoryService historyService;

    private SqlEditorProperties properties;
    private SqlEditorService service;

    @BeforeEach
    void setUp() {
        properties = new SqlEditorProperties();
        properties.setMaxScriptLength(100);
        service = new SqlEditorService(properties, validator, runner, auditService, historyService);
    }

    private static SqlExecutionResponseDTO response(SqlExecutionStatus status) {
        return new SqlExecutionResponseDTO(status, 5L, List.of(), null);
    }

    private void stubValidSelect(String sql) {
        when(validator.validate(sql, 1)).thenReturn(new ValidatedStatement(1, sql, SqlStatementType.QUERY));
    }

    private static SqlHistoryDTO entry(long id, SqlExecutionStatus status) {
        return new SqlHistoryDTO(id, "x", status, 1L, null);
    }

    @Test
    @DisplayName("SUCCESS: records history then audit and returns the runner response")
    void successRecordsHistoryAndAudit() {
        String sql = "SELECT 1";
        stubValidSelect(sql);
        SqlExecutionResponseDTO expected = response(SqlExecutionStatus.SUCCESS);
        when(runner.run(any())).thenReturn(expected);
        when(historyService.save(eq(USER), eq(sql), eq(SqlExecutionStatus.SUCCESS), anyLong()))
                .thenReturn(entry(7L, SqlExecutionStatus.SUCCESS));

        SqlExecutionResponseDTO actual = service.execute(sql, USER);

        assertThat(actual).isSameAs(expected);
        InOrder order = inOrder(runner, historyService, auditService);
        order.verify(runner).run(any());
        order.verify(historyService).save(eq(USER), eq(sql), eq(SqlExecutionStatus.SUCCESS), anyLong());
        ArgumentCaptor<AuditLogEntry> captor = ArgumentCaptor.forClass(AuditLogEntry.class);
        order.verify(auditService).log(captor.capture());
        AuditLogEntry audit = captor.getValue();
        assertThat(audit.username()).isEqualTo(USER);
        assertThat(audit.operationType()).isEqualTo(OperationType.EXECUTE);
        assertThat(audit.section()).isEqualTo(AuditSection.SYSTEM);
        assertThat(audit.entityName()).isEqualTo("SqlEditor");
        assertThat(audit.entityId()).isEqualTo("7");
        assertThat(text(audit)).contains("SUCCESS").contains(sql);
    }

    @Test
    @DisplayName("FAILED: returns the response and records history and audit as FAILED")
    void failedRecordsHistoryAndAudit() {
        String sql = "UPDATE t SET a = 1";
        when(validator.validate(sql, 1)).thenReturn(new ValidatedStatement(1, sql, SqlStatementType.UPDATE));
        SqlExecutionResponseDTO expected = response(SqlExecutionStatus.FAILED);
        when(runner.run(any())).thenReturn(expected);

        SqlExecutionResponseDTO actual = service.execute(sql, USER);

        assertThat(actual.status()).isEqualTo(SqlExecutionStatus.FAILED);
        verify(historyService).save(eq(USER), eq(sql), eq(SqlExecutionStatus.FAILED), anyLong());
        ArgumentCaptor<AuditLogEntry> captor = ArgumentCaptor.forClass(AuditLogEntry.class);
        verify(auditService).log(captor.capture());
        assertThat(text(captor.getValue())).contains("FAILED");
    }

    @Test
    @DisplayName("REJECTED: throws ValidationException, runs nothing and records REJECTED")
    void rejectedDoesNotExecute() {
        String sql = "DROP TABLE t";
        when(validator.validate(sql, 1)).thenThrow(new ValidationException("not allowed"));

        assertThatThrownBy(() -> service.execute(sql, USER)).isInstanceOf(ValidationException.class);

        verifyNoInteractions(runner);
        verify(historyService).save(eq(USER), eq(sql), eq(SqlExecutionStatus.REJECTED), anyLong());
        ArgumentCaptor<AuditLogEntry> captor = ArgumentCaptor.forClass(AuditLogEntry.class);
        verify(auditService).log(captor.capture());
        assertThat(text(captor.getValue())).contains("REJECTED");
    }

    @Test
    @DisplayName("Rejection of a later statement runs none of the earlier ones")
    void rejectionOfLaterStatementRunsNothing() {
        String sql = "SELECT 1; DROP TABLE t";
        when(validator.validate("SELECT 1", 1))
                .thenReturn(new ValidatedStatement(1, "SELECT 1", SqlStatementType.QUERY));
        when(validator.validate("DROP TABLE t", 2)).thenThrow(new ValidationException("not allowed"));

        assertThatThrownBy(() -> service.execute(sql, USER)).isInstanceOf(ValidationException.class);

        verify(runner, never()).run(any());
    }

    @Test
    @DisplayName("Script longer than the limit is rejected before validation or execution")
    void tooLongScriptIsRejected() {
        String sql = "x".repeat(101);

        assertThatThrownBy(() -> service.execute(sql, USER))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("100");

        verifyNoInteractions(validator, runner);
        verify(historyService).save(eq(USER), eq(sql), eq(SqlExecutionStatus.REJECTED), anyLong());
        verify(auditService).log(any(AuditLogEntry.class));
    }

    @Test
    @DisplayName("Script exactly at the limit is accepted")
    void scriptAtLimitIsAccepted() {
        String sql = "SELECT " + "1".repeat(93);
        stubValidSelect(sql);
        when(runner.run(any())).thenReturn(response(SqlExecutionStatus.SUCCESS));

        assertThat(sql).hasSize(100);
        assertThat(service.execute(sql, USER).status()).isEqualTo(SqlExecutionStatus.SUCCESS);
    }

    @Test
    @DisplayName("Empty script is rejected")
    void emptyScriptIsRejected() {
        assertThatThrownBy(() -> service.execute("  ; ", USER)).isInstanceOf(ValidationException.class);

        verifyNoInteractions(runner);
        verify(historyService).save(eq(USER), anyString(), eq(SqlExecutionStatus.REJECTED), anyLong());
    }

    @Test
    @DisplayName("A history failure does not alter the response and audit is still written")
    void historyFailureDoesNotAlterResponse() {
        String sql = "SELECT 1";
        stubValidSelect(sql);
        SqlExecutionResponseDTO expected = response(SqlExecutionStatus.SUCCESS);
        when(runner.run(any())).thenReturn(expected);
        when(historyService.save(anyString(), anyString(), any(), anyLong()))
                .thenThrow(new IllegalStateException("db down"));

        assertThat(service.execute(sql, USER)).isSameAs(expected);

        verify(auditService).log(any(AuditLogEntry.class));
    }

    @Test
    @DisplayName("An audit failure does not alter the response")
    void auditFailureDoesNotAlterResponse() {
        String sql = "SELECT 1";
        stubValidSelect(sql);
        SqlExecutionResponseDTO expected = response(SqlExecutionStatus.SUCCESS);
        when(runner.run(any())).thenReturn(expected);
        doThrow(new IllegalStateException("audit down")).when(auditService).log(any(AuditLogEntry.class));

        assertThat(service.execute(sql, USER)).isSameAs(expected);

        verify(historyService).save(eq(USER), eq(sql), eq(SqlExecutionStatus.SUCCESS), anyLong());
    }

    @Test
    @DisplayName("Audit or history failures on a rejection keep the ValidationException")
    void recordingFailuresKeepRejection() {
        String sql = "DROP TABLE t";
        when(validator.validate(sql, 1)).thenThrow(new ValidationException("not allowed"));
        when(historyService.save(anyString(), anyString(), any(), anyLong()))
                .thenThrow(new IllegalStateException("db down"));
        doThrow(new IllegalStateException("audit down")).when(auditService).log(any(AuditLogEntry.class));

        assertThatThrownBy(() -> service.execute(sql, USER))
                .isInstanceOf(ValidationException.class)
                .hasMessage("not allowed");
    }

    @Test
    @DisplayName("Audit detail does not include returned rows")
    void auditDetailHasNoRows() {
        String sql = "SELECT secret FROM t";
        stubValidSelect(sql);
        when(runner.run(any())).thenReturn(response(SqlExecutionStatus.SUCCESS));

        service.execute(sql, USER);

        ArgumentCaptor<AuditLogEntry> captor = ArgumentCaptor.forClass(AuditLogEntry.class);
        verify(auditService).log(captor.capture());
        assertThat(text(captor.getValue())).isEqualTo("[SUCCESS] " + sql);
    }

    /** English text of the detail message of an audit entry. */
    private static String text(AuditLogEntry entry) {
        return AuditMessages.resolve(entry.detailKey(), entry.detailArgs(), Locale.ENGLISH);
    }
}
