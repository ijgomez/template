package org.myorganization.template.core.service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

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
import org.myorganization.template.domain.entity.Report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/**
 * Property-based test verifying that replacing the reports of a profile is exact.
 *
 * <p>Feature: profile-reports-association, Property 3: Reemplazo de informes de un perfil es exacto
 * (ida y vuelta)</p>
 *
 * <p><b>Validates: Requirements 5.2, 5.3, 5.4, 5.7, 5.11</b></p>
 *
 * <p>For any valid profile and any duplicate-free list of existing report ids, creating the profile
 * and then updating it with another list yields, through {@code findById}, exactly the written set
 * of report ids (order-insensitive). The profile2report repository is an in-memory fake.</p>
 */
class ProfileServiceReportsCrudRoundTripPropertyTest {

    private static final long PROFILE_ID = 99L;

    @Property(tries = 100)
    void createAndUpdateRoundTripPreservesReportIds(
            @ForAll("validProfileDTOs") ProfileDTO createDto,
            @ForAll("reportIdLists") List<Long> updateReportIds) {
        // given: in-memory fake of profile2report plus mocked collaborators
        ProfileRepository profileRepository = Mockito.mock(ProfileRepository.class);
        Profile2ActionRepository profile2ActionRepository = Mockito.mock(Profile2ActionRepository.class);
        ActionRepository actionRepository = Mockito.mock(ActionRepository.class);
        Profile2ReportRepository profile2ReportRepository = Mockito.mock(Profile2ReportRepository.class);
        ReportRepository reportRepository = Mockito.mock(ReportRepository.class);

        Map<Long, Set<Long>> store = new HashMap<>();
        Profile[] persisted = new Profile[1];

        when(profileRepository.existsByName(anyString())).thenReturn(false);
        when(profileRepository.save(any(Profile.class))).thenAnswer(inv -> {
            Profile profile = inv.getArgument(0);
            profile.setId(PROFILE_ID);
            persisted[0] = profile;
            return profile;
        });
        when(profileRepository.findById(PROFILE_ID)).thenAnswer(inv -> Optional.ofNullable(persisted[0]));
        when(profile2ActionRepository.findByIdProfileId(anyLong())).thenReturn(List.of());
        when(reportRepository.findById(anyLong())).thenAnswer(inv -> {
            Report report = new Report();
            report.setId(inv.getArgument(0));
            return Optional.of(report);
        });
        when(profile2ReportRepository.save(any(Profile2Report.class))).thenAnswer(inv -> {
            Profile2Report p2r = inv.getArgument(0);
            store.computeIfAbsent(p2r.getId().getProfileId(), k -> new LinkedHashSet<>())
                    .add(p2r.getId().getReportId());
            return p2r;
        });
        Mockito.doAnswer(inv -> {
            store.remove(inv.<Long>getArgument(0));
            return null;
        }).when(profile2ReportRepository).deleteByIdProfileId(anyLong());
        when(profile2ReportRepository.findByIdProfileId(anyLong())).thenAnswer(inv -> {
            Long profileId = inv.getArgument(0);
            List<Profile2Report> result = new ArrayList<>();
            for (Long reportId : store.getOrDefault(profileId, Set.of())) {
                Profile profile = new Profile();
                profile.setId(profileId);
                Report report = new Report();
                report.setId(reportId);
                result.add(new Profile2Report(profile, report));
            }
            return result;
        });

        ProfileService service = new ProfileService(profileRepository, profile2ActionRepository,
                actionRepository, profile2ReportRepository, reportRepository);

        // when: create, then retrieve
        ProfileDTO created = service.create(createDto);
        ProfileDTO afterCreate = service.findById(PROFILE_ID);

        // then: created set is exactly the requested set
        assertThat(created.reportIds()).containsExactlyInAnyOrderElementsOf(createDto.reportIds());
        assertThat(afterCreate.reportIds()).containsExactlyInAnyOrderElementsOf(createDto.reportIds());
        assertThat(new HashSet<>(afterCreate.reportIds())).hasSameSizeAs(afterCreate.reportIds());

        // when: update replaces the set, then retrieve
        ProfileDTO updateDto = new ProfileDTO(PROFILE_ID, createDto.name(), createDto.description(),
                List.of(), updateReportIds, null, null);
        ProfileDTO updated = service.update(PROFILE_ID, updateDto);
        ProfileDTO afterUpdate = service.findById(PROFILE_ID);

        // then: only the new set remains, nothing from the previous one
        assertThat(updated.reportIds()).containsExactlyInAnyOrderElementsOf(updateReportIds);
        assertThat(afterUpdate.reportIds()).containsExactlyInAnyOrderElementsOf(updateReportIds);
        assertThat(afterUpdate.name()).isEqualTo(createDto.name());
        assertThat(afterUpdate.description()).isEqualTo(createDto.description());
    }

    @Provide
    Arbitrary<List<Long>> reportIdLists() {
        return Arbitraries.longs()
                .between(1L, 50L)
                .list()
                .ofMinSize(0)
                .ofMaxSize(8)
                .uniqueElements();
    }

    @Provide
    Arbitrary<ProfileDTO> validProfileDTOs() {
        Arbitrary<String> names = Arbitraries.strings().alpha().ofMinLength(1).ofMaxLength(50);
        Arbitrary<String> descriptions = Arbitraries.strings().alpha().ofMaxLength(200).injectNull(0.2);

        return Combinators.combine(names, descriptions, reportIdLists())
                .as((name, description, reportIds) ->
                        new ProfileDTO(null, name, description, List.of(), reportIds, null, null));
    }
}
