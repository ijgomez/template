package org.myorganization.template.domain.entity;

import org.myorganization.template.domain.enums.SqlExecutionStatus;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/**
 * History entry of a SQL script executed from the SQL editor, owned by a user.
 */
@Entity
@Table(name = "sql_history")
@Getter
@Setter
public class SqlHistory extends BaseEntity {

    @Column(name = "username", nullable = false, length = 100)
    private String username;

    @Column(name = "sql_text", nullable = false, columnDefinition = "text")
    private String sqlText;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private SqlExecutionStatus status;

    @Column(name = "duration_ms", nullable = false)
    private Long durationMs;
}
