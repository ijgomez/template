package org.myorganization.template.core.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import org.mockito.Mockito;
import org.myorganization.template.core.repository.Profile2ReportRepository;
import org.myorganization.template.core.repository.ReportRepository;
import org.myorganization.template.core.repository.UserRepository;
import org.myorganization.template.domain.dto.ReportDTO;
import org.myorganization.template.domain.entity.Profile;
import org.myorganization.template.domain.entity.Profile2Report;
import org.myorganization.template.domain.entity.Report;
import org.myorganization.template.domain.entity.User;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Feature: profile-reports-association, Property 1
 *
 * <p>Property 1: Informes visibles = informes del perfil del usuario.</p>
 *
 * <p><b>Validates: Requirements 4.1, 4.2, 4.3, 4.9, 4.10</b></p>
 */
class ReportServiceVisibleReportsPropertyTest {

    private static final long PROFILE_ID = 7L;
    private static final long USER_A = 1L;
    private static final long USER_B = 2L;

    /** Distinct report ids (0..15 elements); the empty set covers "profile without reports". */
    @Provide
    Arbitrary<Set<Long>> reportIdSets() {
        return Arbitraries.longs().between(1L, 1000L).set().ofMinSize(0).ofMaxSize(15);
    }

    @Property(tries = 100)
    void visibleReports_areExactlyTheReportsOfTheUserProfile(
            @ForAll("reportIdSets") Set<Long> reportIds) {
        // given: two users sharing the same profile
        Profile profile = profile();
        ReportRepository reportRepository = Mockito.mock(ReportRepository.class);
        Profile2ReportRepository p2rRepository = Mockito.mock(Profile2ReportRepository.class);
        UserRepository userRepository = Mockito.mock(UserRepository.class);

        List<Profile2Report> associations = new ArrayList<>();
        for (Long reportId : reportIds) {
            associations.add(new Profile2Report(profile, report(reportId)));
        }
        Mockito.when(p2rRepository.findByIdProfileId(PROFILE_ID)).thenReturn(associations);
        Mockito.when(userRepository.findById(USER_A)).thenReturn(Optional.of(user(USER_A, profile)));
        Mockito.when(userRepository.findById(USER_B)).thenReturn(Optional.of(user(USER_B, profile)));

        ReportService service = new ReportService(reportRepository, p2rRepository, userRepository,
                org.mockito.Mockito.mock(org.myorganization.template.core.repository.ReportDefinitionRepository.class),
                org.mockito.Mockito.mock(ReportDefinitionValidator.class),
                org.mockito.Mockito.mock(ReportParameterConverter.class),
                org.mockito.Mockito.mock(ReportQueryExecutor.class),
                new org.myorganization.template.core.config.ReportProperties());

        // when
        List<Long> idsA = service.findByUser(USER_A).stream().map(ReportDTO::id).toList();
        List<Long> idsB = service.findByUser(USER_B).stream().map(ReportDTO::id).toList();

        // then: exactly the profile reports, no duplicates (4.1, 4.9)
        assertThat(idsA).doesNotHaveDuplicates().containsExactlyInAnyOrderElementsOf(reportIds);
        // empty profile gives empty list (4.3)
        if (reportIds.isEmpty()) {
            assertThat(idsA).isEmpty();
        }
        // same profile, same list regardless of user (4.10)
        assertThat(idsB).isEqualTo(idsA);
    }

    @Property(tries = 100)
    void userWithoutProfile_seesNoReports(@ForAll("reportIdSets") Set<Long> reportIds) {
        // given: some associations exist, but the user has no profile
        Profile otherProfile = profile();
        ReportRepository reportRepository = Mockito.mock(ReportRepository.class);
        Profile2ReportRepository p2rRepository = Mockito.mock(Profile2ReportRepository.class);
        UserRepository userRepository = Mockito.mock(UserRepository.class);

        List<Profile2Report> associations = new ArrayList<>();
        for (Long reportId : reportIds) {
            associations.add(new Profile2Report(otherProfile, report(reportId)));
        }
        Mockito.when(p2rRepository.findByIdProfileId(PROFILE_ID)).thenReturn(associations);
        Mockito.when(userRepository.findById(USER_A)).thenReturn(Optional.of(user(USER_A, null)));

        ReportService service = new ReportService(reportRepository, p2rRepository, userRepository,
                org.mockito.Mockito.mock(org.myorganization.template.core.repository.ReportDefinitionRepository.class),
                org.mockito.Mockito.mock(ReportDefinitionValidator.class),
                org.mockito.Mockito.mock(ReportParameterConverter.class),
                org.mockito.Mockito.mock(ReportQueryExecutor.class),
                new org.myorganization.template.core.config.ReportProperties());

        // when / then (4.2)
        assertThat(service.findByUser(USER_A)).isEmpty();
    }

    private static Profile profile() {
        Profile profile = new Profile();
        profile.setId(PROFILE_ID);
        return profile;
    }

    private static User user(Long id, Profile profile) {
        User user = new User();
        user.setId(id);
        user.setProfile(profile);
        return user;
    }

    private static Report report(Long id) {
        Report report = new Report();
        report.setId(id);
        report.setName("Report " + id);
        return report;
    }
}
