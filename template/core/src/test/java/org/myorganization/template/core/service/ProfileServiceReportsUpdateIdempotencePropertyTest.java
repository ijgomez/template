package org.myorganization.template.core.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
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
import org.myorganization.template.domain.entity.Profile;
import org.myorganization.template.domain.entity.Profile2Report;
import org.myorganization.template.domain.entity.Profile2ReportPK;
import org.myorganization.template.domain.entity.Report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;

/**
 * Property-based test verifying that updating a profile's reports twice with the same
 * {@code reportIds} leaves the same set of associations as after the first update.
 *
 * <p>Feature: profile-reports-association, Property 4: La actualización de informes de un perfil
 * es idempotente</p>
 *
 * <p><b>Validates: Requirements 5.12</b></p>
 */
class ProfileServiceReportsUpdateIdempotencePropertyTest {

    private static final long PROFILE_ID = 7L;

    @Property(tries = 100)
    void updatingReportsTwiceWithSameIdsIsIdempotent(
            @ForAll("initialReportIds") List<Long> initialIds,
            @ForAll("validProfileDTOs") ProfileDTO requested) {

        // given: in-memory fake of profile2report seeded with the initial associations
        Set<Long> store = new TreeSet<>(initialIds);

        ProfileRepository profileRepository = Mockito.mock(ProfileRepository.class);
        Profile2ActionRepository profile2ActionRepository = Mockito.mock(Profile2ActionRepository.class);
        ActionRepository actionRepository = Mockito.mock(ActionRepository.class);
        Profile2ReportRepository profile2ReportRepository = Mockito.mock(Profile2ReportRepository.class);
        ReportRepository reportRepository = Mockito.mock(ReportRepository.class);

        ProfileService service = new ProfileService(profileRepository, profile2ActionRepository,
                actionRepository, profile2ReportRepository, reportRepository);

        Profile profile = new Profile();
        profile.setId(PROFILE_ID);
        profile.setName(requested.name());
        profile.setDescription(requested.description());
        when(profileRepository.findById(PROFILE_ID)).thenReturn(Optional.of(profile));
        when(profileRepository.save(any(Profile.class))).thenAnswer(inv -> inv.getArgument(0));

        when(reportRepository.findById(anyLong())).thenAnswer(inv -> {
            Report report = new Report();
            report.setId(inv.getArgument(0));
            return Optional.of(report);
        });

        when(profile2ReportRepository.findByIdProfileId(PROFILE_ID)).thenAnswer(inv -> {
            List<Profile2Report> result = new ArrayList<>();
            for (Long reportId : store) {
                Profile2Report p2r = new Profile2Report();
                p2r.setId(new Profile2ReportPK(PROFILE_ID, reportId));
                result.add(p2r);
            }
            return result;
        });
        doAnswer(inv -> {
            store.clear();
            return null;
        }).when(profile2ReportRepository).deleteByIdProfileId(PROFILE_ID);
        when(profile2ReportRepository.save(any(Profile2Report.class))).thenAnswer(inv -> {
            Profile2Report p2r = inv.getArgument(0);
            store.add(p2r.getReport().getId());
            return p2r;
        });

        // when: first update
        service.update(PROFILE_ID, requested);
        Set<Long> afterFirst = new TreeSet<>(store);

        // when: second update with the same payload
        service.update(PROFILE_ID, requested);
        Set<Long> afterSecond = new TreeSet<>(store);

        // then: the association set is the requested one and unchanged by the second update
        assertThat(afterFirst).containsExactlyInAnyOrderElementsOf(requested.reportIds());
        assertThat(afterSecond).isEqualTo(afterFirst);
        assertThat(service.findById(PROFILE_ID).reportIds())
                .containsExactlyInAnyOrderElementsOf(afterFirst);
    }

    @Provide
    Arbitrary<List<Long>> initialReportIds() {
        return reportIdLists();
    }

    @Provide
    Arbitrary<ProfileDTO> validProfileDTOs() {
        Arbitrary<String> names = Arbitraries.strings().alpha().ofMinLength(1).ofMaxLength(50);
        Arbitrary<String> descriptions = Arbitraries.strings().alpha().ofMaxLength(200).injectNull(0.2);

        return Combinators.combine(names, descriptions, reportIdLists())
                .as((name, description, reportIds) ->
                        new ProfileDTO(null, name, description, List.of(), reportIds, null, null));
    }

    private Arbitrary<List<Long>> reportIdLists() {
        return Arbitraries.longs().between(1L, 50L).list().ofMinSize(0).ofMaxSize(8).uniqueElements();
    }
}
