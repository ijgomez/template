package org.myorganization.template.core.service;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.myorganization.template.core.audit.AuditDetailContext;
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
import org.myorganization.template.domain.entity.User;
import org.myorganization.template.domain.exception.EntityInUseException;
import org.myorganization.template.domain.exception.EntityNotFoundException;
import org.myorganization.template.domain.exception.ValidationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests of {@link ProfileService} covering the profile-report association
 * ({@code reportIds}).
 */
@ExtendWith(MockitoExtension.class)
class ProfileServiceReportsTest {

    @Mock
    private ProfileRepository profileRepository;

    @Mock
    private Profile2ActionRepository profile2ActionRepository;

    @Mock
    private ActionRepository actionRepository;

    @Mock
    private Profile2ReportRepository profile2ReportRepository;

    @Mock
    private ReportRepository reportRepository;

    private ProfileService profileService;

    @BeforeEach
    void setUp() {
        profileService = new ProfileService(profileRepository, profile2ActionRepository, actionRepository,
                profile2ReportRepository, reportRepository);
    }

    @AfterEach
    void cleanUp() {
        SecurityContextHolder.clearContext();
        AuditDetailContext.clear();
    }

    // --- create ---

    @Test
    @DisplayName("create: with reportIds and PROFILE_GRANT persists one association per report")
    void create_withReports_persistsAssociations() {
        // given
        authenticateWith("PROFILE_WRITE", "PROFILE_GRANT");
        ProfileDTO dto = new ProfileDTO(null, "EDITOR", "desc", List.of(), List.of(1L, 2L), null, null);
        when(profileRepository.existsByName("EDITOR")).thenReturn(false);
        when(profileRepository.save(any(Profile.class))).thenReturn(profile(5L, "EDITOR"));
        when(reportRepository.findById(1L)).thenReturn(Optional.of(report(1L)));
        when(reportRepository.findById(2L)).thenReturn(Optional.of(report(2L)));

        // when
        ProfileDTO result = profileService.create(dto);

        // then
        assertThat(result.reportIds()).containsExactly(1L, 2L);
        verify(profile2ReportRepository, times(2)).save(any(Profile2Report.class));
    }

    @Test
    @DisplayName("create: non-existent report throws EntityNotFoundException")
    void create_nonExistentReport_throwsEntityNotFound() {
        // given
        authenticateWith("PROFILE_WRITE", "PROFILE_GRANT");
        ProfileDTO dto = new ProfileDTO(null, "EDITOR", "desc", List.of(), List.of(99L), null, null);
        when(profileRepository.existsByName("EDITOR")).thenReturn(false);
        when(profileRepository.save(any(Profile.class))).thenReturn(profile(5L, "EDITOR"));
        when(reportRepository.findById(99L)).thenReturn(Optional.empty());

        // when / then
        assertThatThrownBy(() -> profileService.create(dto))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessageContaining("Report");
        verify(profile2ReportRepository, never()).save(any());
    }

    @Test
    @DisplayName("create: duplicate reportIds throws ValidationException")
    void create_duplicateReports_throwsValidation() {
        // given
        ProfileDTO dto = new ProfileDTO(null, "EDITOR", "desc", List.of(), List.of(1L, 2L, 1L), null, null);

        // when / then
        assertThatThrownBy(() -> profileService.create(dto))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("duplicates");
        verify(profileRepository, never()).save(any());
    }

    @Test
    @DisplayName("create: reportIds without PROFILE_GRANT throws AccessDeniedException")
    void create_reportsWithoutGrant_throwsAccessDenied() {
        // given
        authenticateWith("PROFILE_WRITE");
        ProfileDTO dto = new ProfileDTO(null, "EDITOR", "desc", List.of(), List.of(1L), null, null);

        // when / then
        assertThatThrownBy(() -> profileService.create(dto))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("PROFILE_GRANT");
        verify(profileRepository, never()).save(any());
        verify(profile2ReportRepository, never()).save(any());
    }

    // --- findById ---

    @Test
    @DisplayName("findById: returns the reportIds of the profile")
    void findById_returnsReportIds() {
        // given
        when(profileRepository.findById(1L)).thenReturn(Optional.of(profile(1L, "ADMIN")));
        when(profile2ReportRepository.findByIdProfileId(1L))
                .thenReturn(List.of(association(1L, 7L), association(1L, 8L)));

        // when
        ProfileDTO result = profileService.findById(1L);

        // then
        assertThat(result.reportIds()).containsExactly(7L, 8L);
    }

    // --- update ---

    @Test
    @DisplayName("update: replaces the report associations when the set changes")
    void update_changedReports_replacesAssociations() {
        // given
        authenticateWith("PROFILE_WRITE", "PROFILE_GRANT");
        Profile profile = profile(1L, "ADMIN");
        when(profileRepository.findById(1L)).thenReturn(Optional.of(profile));
        when(profile2ReportRepository.findByIdProfileId(1L)).thenReturn(List.of(association(1L, 1L)));
        when(profileRepository.save(any(Profile.class))).thenReturn(profile);
        when(reportRepository.findById(2L)).thenReturn(Optional.of(report(2L)));
        when(reportRepository.findById(3L)).thenReturn(Optional.of(report(3L)));
        ProfileDTO dto = new ProfileDTO(1L, "ADMIN", "desc", List.of(), List.of(2L, 3L), null, null);

        // when
        ProfileDTO result = profileService.update(1L, dto);

        // then
        assertThat(result.reportIds()).containsExactly(2L, 3L);
        verify(profile2ReportRepository).deleteByIdProfileId(1L);
        verify(profile2ReportRepository, times(2)).save(any(Profile2Report.class));
    }

    @Test
    @DisplayName("update: non-existent report throws EntityNotFoundException")
    void update_nonExistentReport_throwsEntityNotFound() {
        // given
        authenticateWith("PROFILE_WRITE", "PROFILE_GRANT");
        Profile profile = profile(1L, "ADMIN");
        when(profileRepository.findById(1L)).thenReturn(Optional.of(profile));
        when(profileRepository.save(any(Profile.class))).thenReturn(profile);
        when(reportRepository.findById(99L)).thenReturn(Optional.empty());
        ProfileDTO dto = new ProfileDTO(1L, "ADMIN", "desc", List.of(), List.of(99L), null, null);

        // when / then
        assertThatThrownBy(() -> profileService.update(1L, dto))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessageContaining("Report");
    }

    @Test
    @DisplayName("update: duplicate reportIds throws ValidationException")
    void update_duplicateReports_throwsValidation() {
        // given
        ProfileDTO dto = new ProfileDTO(1L, "ADMIN", "desc", List.of(), List.of(4L, 4L), null, null);

        // when / then
        assertThatThrownBy(() -> profileService.update(1L, dto))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("duplicates");
        verify(profile2ReportRepository, never()).deleteByIdProfileId(any());
    }

    @Test
    @DisplayName("update: changing reports without PROFILE_GRANT throws AccessDeniedException and keeps associations")
    void update_changedReportsWithoutGrant_throwsAccessDenied() {
        // given
        authenticateWith("PROFILE_WRITE");
        when(profileRepository.findById(1L)).thenReturn(Optional.of(profile(1L, "ADMIN")));
        when(profile2ReportRepository.findByIdProfileId(1L)).thenReturn(List.of(association(1L, 1L)));
        ProfileDTO dto = new ProfileDTO(1L, "ADMIN", "desc", List.of(), List.of(2L), null, null);

        // when / then
        assertThatThrownBy(() -> profileService.update(1L, dto))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("PROFILE_GRANT");
        verify(profile2ReportRepository, never()).deleteByIdProfileId(any());
        verify(profile2ReportRepository, never()).save(any());
    }

    @Test
    @DisplayName("update: same report set without PROFILE_GRANT succeeds")
    void update_sameReportsWithoutGrant_succeeds() {
        // given
        authenticateWith("PROFILE_WRITE");
        Profile profile = profile(1L, "ADMIN");
        when(profileRepository.findById(1L)).thenReturn(Optional.of(profile));
        when(profile2ReportRepository.findByIdProfileId(1L)).thenReturn(List.of(association(1L, 1L)));
        when(profileRepository.save(any(Profile.class))).thenReturn(profile);
        when(reportRepository.findById(1L)).thenReturn(Optional.of(report(1L)));
        ProfileDTO dto = new ProfileDTO(1L, "ADMIN", "new desc", List.of(), List.of(1L), null, null);

        // when
        ProfileDTO result = profileService.update(1L, dto);

        // then
        assertThat(result.reportIds()).containsExactly(1L);
    }

    // --- delete ---

    @Test
    @DisplayName("delete: profile without users removes its report associations")
    void delete_withoutUsers_removesReportAssociations() {
        // given
        Profile profile = profile(1L, "ADMIN");
        when(profileRepository.findById(1L)).thenReturn(Optional.of(profile));

        // when
        profileService.delete(1L);

        // then
        verify(profile2ReportRepository).deleteByIdProfileId(1L);
        verify(profileRepository).delete(profile);
    }

    @Test
    @DisplayName("delete: profile with users throws EntityInUseException and keeps report associations")
    void delete_withUsers_throwsEntityInUseAndKeepsAssociations() {
        // given
        Profile profile = profile(1L, "ADMIN");
        profile.setUsers(List.of(new User()));
        when(profileRepository.findById(1L)).thenReturn(Optional.of(profile));

        // when / then
        assertThatThrownBy(() -> profileService.delete(1L))
                .isInstanceOf(EntityInUseException.class);
        verify(profile2ReportRepository, never()).deleteByIdProfileId(any());
        verify(profileRepository, never()).delete(any(Profile.class));
    }

    // --- helpers ---

    private Profile profile(Long id, String name) {
        Profile profile = new Profile();
        profile.setId(id);
        profile.setName(name);
        profile.setDescription("desc");
        profile.setUsers(Collections.emptyList());
        return profile;
    }

    private Report report(Long id) {
        Report report = new Report();
        report.setId(id);
        return report;
    }

    private Profile2Report association(Long profileId, Long reportId) {
        Profile2Report association = new Profile2Report();
        association.setId(new Profile2ReportPK(profileId, reportId));
        return association;
    }

    private void authenticateWith(String... authorities) {
        List<SimpleGrantedAuthority> granted = Arrays.stream(authorities)
                .map(SimpleGrantedAuthority::new)
                .toList();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("admin", "n/a", granted));
    }
}
