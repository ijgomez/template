package org.myorganization.template.core.service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.Tuple;
import org.myorganization.template.core.audit.AuditDetailContext;
import org.myorganization.template.core.repository.ActionRepository;
import org.myorganization.template.core.repository.Profile2ActionRepository;
import org.myorganization.template.core.repository.Profile2ReportRepository;
import org.myorganization.template.core.repository.ProfileRepository;
import org.myorganization.template.core.repository.ReportRepository;
import org.myorganization.template.domain.dto.ProfileDTO;
import org.myorganization.template.domain.entity.Profile;
import org.myorganization.template.domain.entity.Profile2Report;
import org.myorganization.template.domain.entity.Report;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Property-based test: PROFILE_GRANT is required on reports only when the report set changes.
 *
 * <p>Feature: profile-reports-association, Property 6: {@code PROFILE_GRANT} se exige si y solo si
 * cambia el conjunto de informes.</p>
 *
 * <p><b>Validates: Requirements 7.1, 7.2, 7.3</b></p>
 *
 * <p>Creation: the authority is required iff {@code reportIds} is neither null nor empty.
 * Update: the authority is required iff the requested set (as a set, not a list) differs from
 * the current one. The caller never holds {@code PROFILE_GRANT}, so a required check surfaces
 * as {@link AccessDeniedException}.</p>
 */
class ProfileServiceReportsGrantPropertyTest {

    private static final Long PROFILE_ID = 1L;

    private ProfileRepository profileRepository;
    private Profile2ActionRepository profile2ActionRepository;
    private Profile2ReportRepository profile2ReportRepository;
    private ReportRepository reportRepository;
    private ProfileService profileService;

    private void setUpService() {
        profileRepository = mock(ProfileRepository.class);
        profile2ActionRepository = mock(Profile2ActionRepository.class);
        profile2ReportRepository = mock(Profile2ReportRepository.class);
        reportRepository = mock(ReportRepository.class);
        profileService = new ProfileService(profileRepository, profile2ActionRepository,
                mock(ActionRepository.class), profile2ReportRepository, reportRepository);

        when(profileRepository.save(any(Profile.class))).thenAnswer(inv -> inv.getArgument(0));
        when(reportRepository.findById(any(Long.class))).thenAnswer(inv -> {
            Report report = new Report();
            report.setId(inv.getArgument(0));
            return Optional.of(report);
        });
    }

    private static void authenticateWithoutGrant() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("user", "n/a",
                        List.of(new SimpleGrantedAuthority("PROFILE_WRITE"))));
    }

    /** Creation input: null, empty, or a list of unique report ids. */
    @Provide
    Arbitrary<List<Long>> creationReportIds() {
        Arbitrary<List<Long>> unique = Arbitraries.longs().between(1L, 1000L)
                .set().ofMinSize(1).ofMaxSize(15)
                .map(s -> new ArrayList<>(s));
        return Arbitraries.oneOf(
                Arbitraries.just((List<Long>) null),
                Arbitraries.just(List.<Long>of()),
                unique);
    }

    /** Update input: (current set, requested unique list); roughly half the cases hold the same set. */
    @Provide
    Arbitrary<net.jqwik.api.Tuple.Tuple2<Set<Long>, List<Long>>> updateScenarios() {
        Arbitrary<Set<Long>> sets = Arbitraries.longs().between(1L, 30L)
                .set().ofMinSize(0).ofMaxSize(10)
                .map(s -> (Set<Long>) new HashSet<>(s));
        return sets.flatMap(current -> Arbitraries.of(true, false).flatMap(same -> {
            Arbitrary<List<Long>> requested = same
                    ? Arbitraries.just(0).map(i -> {
                        List<Long> shuffled = new ArrayList<>(current);
                        Collections.shuffle(shuffled);
                        return shuffled;
                    })
                    : Arbitraries.longs().between(1L, 30L).set().ofMinSize(0).ofMaxSize(10)
                            .map(s -> (List<Long>) new ArrayList<>(s));
            return requested.map(r -> Tuple.of(current, r));
        }));
    }

    @Property(tries = 100)
    void create_requiresProfileGrantIffReportIdsNotEmpty(
            @ForAll("creationReportIds") List<Long> reportIds) {
        setUpService();
        authenticateWithoutGrant();
        try {
            ProfileDTO dto = new ProfileDTO(null, "P", "d", null, reportIds, null, null);
            boolean grantRequired = reportIds != null && !reportIds.isEmpty();

            if (grantRequired) {
                assertThatThrownBy(() -> profileService.create(dto))
                        .isInstanceOf(AccessDeniedException.class)
                        .hasMessageContaining("PROFILE_GRANT");
            } else {
                assertThatCode(() -> profileService.create(dto)).doesNotThrowAnyException();
            }
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Property(tries = 100)
    void update_requiresProfileGrantIffReportSetChanges(
            @ForAll("updateScenarios") net.jqwik.api.Tuple.Tuple2<Set<Long>, List<Long>> scenario) {
        setUpService();
        authenticateWithoutGrant();
        try {
            Set<Long> current = scenario.get1();
            List<Long> requested = scenario.get2();

            Profile profile = new Profile();
            profile.setId(PROFILE_ID);
            profile.setName("P");
            when(profileRepository.findById(PROFILE_ID)).thenReturn(Optional.of(profile));
            when(profile2ReportRepository.findByIdProfileId(PROFILE_ID)).thenReturn(
                    current.stream().map(rid -> {
                        Report report = new Report();
                        report.setId(rid);
                        return new Profile2Report(profile, report);
                    }).toList());

            ProfileDTO dto = new ProfileDTO(PROFILE_ID, "P", "d", null, requested, null, null);
            boolean grantRequired = !new HashSet<>(requested).equals(current);

            if (grantRequired) {
                assertThatThrownBy(() -> profileService.update(PROFILE_ID, dto))
                        .isInstanceOf(AccessDeniedException.class)
                        .hasMessageContaining("PROFILE_GRANT");
            } else {
                assertThatCode(() -> profileService.update(PROFILE_ID, dto)).doesNotThrowAnyException();
                assertThat(requested).containsExactlyInAnyOrderElementsOf(current);
            }
        } finally {
            AuditDetailContext.clear();
            SecurityContextHolder.clearContext();
        }
    }
}
