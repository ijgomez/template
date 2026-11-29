package org.myorganization.template.core.service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import org.mockito.Mockito;
import org.myorganization.template.core.repository.ActionRepository;
import org.myorganization.template.core.repository.Profile2ActionRepository;
import org.myorganization.template.core.repository.Profile2ReportRepository;
import org.myorganization.template.core.repository.ProfileRepository;
import org.myorganization.template.core.repository.ReportRepository;
import org.myorganization.template.domain.dto.ProfileDTO;
import org.myorganization.template.domain.exception.ValidationException;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * Property-based test: duplicate report IDs in a profile are always rejected.
 *
 * <p><b>Validates: Requirements 5.5</b></p>
 *
 * <p>Feature: profile-reports-association, Property 5: for any {@code reportIds}
 * list containing at least one repeated identifier, {@code ProfileService.create}
 * and {@code update} throw {@link ValidationException} and persist nothing.</p>
 */
class ProfileServiceDuplicateReportsPropertyTest {

    /**
     * Generates a list of report IDs that always contains at least one duplicate.
     * Strategy: generate a base list of 1-20 IDs, then insert a copy of one of them.
     */
    @Provide
    Arbitrary<List<Long>> reportIdsWithDuplicates() {
        return Arbitraries.longs().between(1L, 1000L)
                .list().ofMinSize(1).ofMaxSize(20)
                .flatMap(baseList -> Arbitraries.integers().between(0, baseList.size() - 1)
                        .map(duplicateIndex -> {
                            List<Long> result = new ArrayList<>(baseList);
                            result.add(baseList.get(duplicateIndex));
                            Collections.shuffle(result);
                            return result;
                        }));
    }

    // Feature: profile-reports-association, Property 5
    @Property(tries = 100)
    void create_withDuplicateReports_alwaysThrowsValidationException(
            @ForAll("reportIdsWithDuplicates") List<Long> duplicateReportIds) {

        ProfileRepository profileRepository = Mockito.mock(ProfileRepository.class);
        Profile2ActionRepository profile2ActionRepository = Mockito.mock(Profile2ActionRepository.class);
        ActionRepository actionRepository = Mockito.mock(ActionRepository.class);
        Profile2ReportRepository profile2ReportRepository = Mockito.mock(Profile2ReportRepository.class);
        ReportRepository reportRepository = Mockito.mock(ReportRepository.class);

        ProfileService profileService = new ProfileService(profileRepository,
                profile2ActionRepository, actionRepository,
                profile2ReportRepository, reportRepository);

        ProfileDTO dto = new ProfileDTO(null, "Test Profile", "A test profile",
                null, duplicateReportIds, null, null);

        assertThatThrownBy(() -> profileService.create(dto))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("duplicates");

        verifyNoInteractions(profileRepository, profile2ActionRepository, actionRepository,
                profile2ReportRepository, reportRepository);
    }

    // Feature: profile-reports-association, Property 5
    @Property(tries = 100)
    void update_withDuplicateReports_alwaysThrowsValidationException(
            @ForAll("reportIdsWithDuplicates") List<Long> duplicateReportIds) {

        ProfileRepository profileRepository = Mockito.mock(ProfileRepository.class);
        Profile2ActionRepository profile2ActionRepository = Mockito.mock(Profile2ActionRepository.class);
        ActionRepository actionRepository = Mockito.mock(ActionRepository.class);
        Profile2ReportRepository profile2ReportRepository = Mockito.mock(Profile2ReportRepository.class);
        ReportRepository reportRepository = Mockito.mock(ReportRepository.class);

        ProfileService profileService = new ProfileService(profileRepository,
                profile2ActionRepository, actionRepository,
                profile2ReportRepository, reportRepository);

        ProfileDTO dto = new ProfileDTO(1L, "Test Profile", "A test profile",
                null, duplicateReportIds, null, null);

        assertThatThrownBy(() -> profileService.update(1L, dto))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("duplicates");

        verifyNoInteractions(profileRepository, profile2ActionRepository, actionRepository,
                profile2ReportRepository, reportRepository);
    }
}
