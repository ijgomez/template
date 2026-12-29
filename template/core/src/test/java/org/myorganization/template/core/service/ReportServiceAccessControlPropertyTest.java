package org.myorganization.template.core.service;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import org.myorganization.template.core.repository.Profile2ReportRepository;
import org.myorganization.template.core.repository.ReportRepository;
import org.myorganization.template.core.repository.UserRepository;
import org.myorganization.template.domain.entity.Profile;
import org.myorganization.template.domain.entity.Profile2Report;
import org.myorganization.template.domain.entity.Report;
import org.myorganization.template.domain.entity.User;
import org.myorganization.template.domain.exception.AccessDeniedException;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Property-based test: report access matches profile membership.
 *
 * <p><b>Validates: Requirements 4.4, 4.5, 4.7</b></p>
 */
class ReportServiceAccessControlPropertyTest {

    private static final long USER_ID = 7L;
    private static final long PROFILE_ID = 3L;

    @Provide
    Arbitrary<Set<Long>> assignedReportIds() {
        return Arbitraries.longs().between(1L, 50L).set().ofMinSize(0).ofMaxSize(15);
    }

    @Provide
    Arbitrary<Long> requestedReportId() {
        return Arbitraries.longs().between(1L, 50L);
    }

    // Feature: profile-reports-association, Property 2: Acceso a un informe coincide con la pertenencia al perfil
    @Property(tries = 100)
    void validateUserAccess_allowsIffReportBelongsToUserProfile(
            @ForAll("assignedReportIds") Set<Long> assigned,
            @ForAll("requestedReportId") Long reportId) {
        // given
        ReportRepository reportRepository = mock(ReportRepository.class);
        Profile2ReportRepository profile2ReportRepository = mock(Profile2ReportRepository.class);
        UserRepository userRepository = mock(UserRepository.class);

        Profile profile = new Profile();
        profile.setId(PROFILE_ID);
        User user = new User();
        user.setId(USER_ID);
        user.setProfile(profile);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));

        List<Profile2Report> associations = assigned.stream().map(id -> {
            Report report = new Report();
            report.setId(id);
            return new Profile2Report(profile, report);
        }).toList();
        when(profile2ReportRepository.findByIdProfileId(PROFILE_ID)).thenReturn(associations);

        ReportService service = new ReportService(reportRepository, profile2ReportRepository, userRepository,
                org.mockito.Mockito.mock(org.myorganization.template.core.repository.ReportDefinitionRepository.class),
                org.mockito.Mockito.mock(ReportDefinitionValidator.class),
                org.mockito.Mockito.mock(ReportParameterConverter.class),
                org.mockito.Mockito.mock(ReportQueryExecutor.class),
                new org.myorganization.template.core.config.ReportProperties());

        // when / then
        if (new HashSet<>(assigned).contains(reportId)) {
            assertThatCode(() -> service.validateUserAccess(USER_ID, reportId)).doesNotThrowAnyException();
        } else {
            assertThatThrownBy(() -> service.validateUserAccess(USER_ID, reportId))
                    .isInstanceOf(AccessDeniedException.class);
        }
    }

    // Feature: profile-reports-association, Property 2: Acceso a un informe coincide con la pertenencia al perfil
    @Property(tries = 100)
    void validateUserAccess_deniesAlwaysWhenUserHasNoProfile(
            @ForAll("requestedReportId") Long reportId) {
        // given
        ReportRepository reportRepository = mock(ReportRepository.class);
        Profile2ReportRepository profile2ReportRepository = mock(Profile2ReportRepository.class);
        UserRepository userRepository = mock(UserRepository.class);

        User user = new User();
        user.setId(USER_ID);
        user.setProfile(null);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        when(profile2ReportRepository.findByIdProfileId(anyLong())).thenReturn(List.of());

        ReportService service = new ReportService(reportRepository, profile2ReportRepository, userRepository,
                org.mockito.Mockito.mock(org.myorganization.template.core.repository.ReportDefinitionRepository.class),
                org.mockito.Mockito.mock(ReportDefinitionValidator.class),
                org.mockito.Mockito.mock(ReportParameterConverter.class),
                org.mockito.Mockito.mock(ReportQueryExecutor.class),
                new org.myorganization.template.core.config.ReportProperties());

        // when / then
        assertThatThrownBy(() -> service.validateUserAccess(USER_ID, reportId))
                .isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(profile2ReportRepository);
    }
}
