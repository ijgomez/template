package org.myorganization.template.domain.entity;

import java.io.Serializable;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;

/**
 * Composite primary key for Profile2Report (profile_fk + report_fk).
 */
@Embeddable
@Getter
@Setter
@EqualsAndHashCode
public class Profile2ReportPK implements Serializable {

    private static final long serialVersionUID = 1L;

    @Column(name = "profile_fk")
    private Long profileId;

    @Column(name = "report_fk")
    private Long reportId;

    public Profile2ReportPK() {
    }

    public Profile2ReportPK(Long profileId, Long reportId) {
        this.profileId = profileId;
        this.reportId = reportId;
    }
}
