package org.myorganization.template.domain.entity;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/**
 * Declarative definition (filters, query and columns) of a {@link Report}.
 * The document is stored as JSON text in a {@code jsonb} column; its structure
 * is described by {@code ReportDefinitionDocument}.
 */
@Entity
@Table(name = "report_definition")
@Getter
@Setter
public class ReportDefinition extends BaseEntity {

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "report_fk", nullable = false, unique = true)
    private Report report;

    @Column(name = "schema_version", nullable = false)
    private Integer schemaVersion;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "definition", nullable = false, columnDefinition = "jsonb")
    private String definition;
}
