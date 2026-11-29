package org.myorganization.template.core.repository;

import java.util.List;

import org.myorganization.template.domain.entity.Profile2Report;
import org.myorganization.template.domain.entity.Profile2ReportPK;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Spring Data JPA repository for Profile2Report join entity.
 */
public interface Profile2ReportRepository extends JpaRepository<Profile2Report, Profile2ReportPK> {

    /**
     * Finds all profile-report associations for a given profile ID.
     *
     * @param profileId the profile identifier
     * @return list of Profile2Report entries
     */
    List<Profile2Report> findByIdProfileId(Long profileId);

    /**
     * Deletes all profile-report associations for a given profile ID.
     *
     * @param profileId the profile identifier
     */
    void deleteByIdProfileId(Long profileId);
}
