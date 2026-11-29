package org.myorganization.template.domain.entity;

import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;

import lombok.Getter;
import lombok.Setter;

/**
 * Join table entity representing the many-to-many relationship between Profile and Report.
 */
@Entity
@Table(name = "profile2report")
@Getter
@Setter
public class Profile2Report {

    @EmbeddedId
    private Profile2ReportPK id;

    @ManyToOne(fetch = FetchType.LAZY)
    @MapsId("profileId")
    @JoinColumn(name = "profile_fk")
    private Profile profile;

    @ManyToOne(fetch = FetchType.LAZY)
    @MapsId("reportId")
    @JoinColumn(name = "report_fk")
    private Report report;

    public Profile2Report() {
    }

    public Profile2Report(Profile profile, Report report) {
        this.profile = profile;
        this.report = report;
        this.id = new Profile2ReportPK(profile.getId(), report.getId());
    }
}
