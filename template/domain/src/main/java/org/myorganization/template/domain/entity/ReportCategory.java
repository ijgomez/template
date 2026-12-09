package org.myorganization.template.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/**
 * Category used to group reports (e.g. "General") in the application menu.
 */
@Entity
@Table(name = "report_category")
@Getter
@Setter
public class ReportCategory extends BaseEntity {

    /** Name of the default category every report belongs to unless stated otherwise. */
    public static final String DEFAULT_NAME = "General";

    @Column(name = "name", nullable = false, unique = true)
    private String name;

    @Column(name = "description")
    private String description;
}
