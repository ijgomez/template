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
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.myorganization.template.core.repository.ActionRepository;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.myorganization.template.core.repository.Profile2ActionRepository;
import org.myorganization.template.core.repository.Profile2ReportRepository;
import org.myorganization.template.core.repository.ReportRepository;
import org.myorganization.template.core.repository.ProfileRepository;
import org.myorganization.template.domain.criteria.ProfileCriteria;
import org.myorganization.template.domain.dto.ProfileDTO;
import org.myorganization.template.domain.entity.Action;
import org.myorganization.template.domain.entity.Profile;
import org.myorganization.template.domain.entity.Profile2Action;
import org.myorganization.template.domain.entity.Profile2ActionPK;
import org.myorganization.template.domain.entity.User;
import org.myorganization.template.domain.exception.DuplicateEntityException;
import org.myorganization.template.domain.exception.EntityInUseException;
import org.myorganization.template.domain.exception.EntityNotFoundException;
import org.myorganization.template.domain.exception.ValidationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProfileServiceTest {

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
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    // --- create ---

    @Test
    @DisplayName("create: valid profile without actions returns created ProfileDTO")
    void create_validProfileWithoutActions_returnsCreatedDTO() {
        ProfileDTO dto = new ProfileDTO(null, "ADMIN", "Administrator profile", List.of(), null, null, null);

        when(profileRepository.existsByName("ADMIN")).thenReturn(false);
        Profile savedProfile = createProfileEntity(1L, "ADMIN", "Administrator profile");
        when(profileRepository.save(any(Profile.class))).thenReturn(savedProfile);

        ProfileDTO result = profileService.create(dto);

        assertThat(result.id()).isEqualTo(1L);
        assertThat(result.name()).isEqualTo("ADMIN");
        assertThat(result.description()).isEqualTo("Administrator profile");
        assertThat(result.actionIds()).isEmpty();
        verify(profileRepository).save(any(Profile.class));
    }

    @Test
    @DisplayName("create: valid profile with actions persists associations")
    void create_validProfileWithActions_persistsAssociations() {
        ProfileDTO dto = new ProfileDTO(null, "EDITOR", "Editor profile", List.of(10L, 20L), null, null, null);

        when(profileRepository.existsByName("EDITOR")).thenReturn(false);
        Profile savedProfile = createProfileEntity(2L, "EDITOR", "Editor profile");
        when(profileRepository.save(any(Profile.class))).thenReturn(savedProfile);

        Action action1 = createActionEntity(10L);
        Action action2 = createActionEntity(20L);
        when(actionRepository.findById(10L)).thenReturn(Optional.of(action1));
        when(actionRepository.findById(20L)).thenReturn(Optional.of(action2));
        when(profile2ActionRepository.save(any(Profile2Action.class))).thenReturn(new Profile2Action());

        ProfileDTO result = profileService.create(dto);

        assertThat(result.id()).isEqualTo(2L);
        assertThat(result.actionIds()).containsExactly(10L, 20L);
        verify(profile2ActionRepository, times(2)).save(any(Profile2Action.class));
    }

    @Test
    @DisplayName("create: duplicate name throws DuplicateEntityException")
    void create_duplicateName_throwsDuplicateEntityException() {
        ProfileDTO dto = new ProfileDTO(null, "ADMIN", "desc", List.of(), null, null, null);
        when(profileRepository.existsByName("ADMIN")).thenReturn(true);

        assertThatThrownBy(() -> profileService.create(dto))
                .isInstanceOf(DuplicateEntityException.class)
                .hasMessageContaining("ADMIN");

        verify(profileRepository, never()).save(any());
    }

    @Test
    @DisplayName("create: duplicate actions in list throws ValidationException")
    void create_duplicateActions_throwsValidationException() {
        ProfileDTO dto = new ProfileDTO(null, "TEST", "desc", List.of(1L, 2L, 1L), null, null, null);

        assertThatThrownBy(() -> profileService.create(dto))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("duplicates");

        verify(profileRepository, never()).save(any());
    }

    @Test
    @DisplayName("create: non-existent action throws EntityNotFoundException")
    void create_nonExistentAction_throwsEntityNotFoundException() {
        ProfileDTO dto = new ProfileDTO(null, "TEST", "desc", List.of(99L), null, null, null);

        when(profileRepository.existsByName("TEST")).thenReturn(false);
        Profile savedProfile = createProfileEntity(1L, "TEST", "desc");
        when(profileRepository.save(any(Profile.class))).thenReturn(savedProfile);
        when(actionRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> profileService.create(dto))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessageContaining("Action");
    }

    // --- findById ---

    @Test
    @DisplayName("findById: existing profile returns ProfileDTO with actions")
    void findById_existingProfile_returnsProfileDTOWithActions() {
        Profile profile = createProfileEntity(1L, "ADMIN", "Admin");
        when(profileRepository.findById(1L)).thenReturn(Optional.of(profile));

        Profile2Action p2a = new Profile2Action();
        p2a.setId(new Profile2ActionPK(1L, 5L));
        when(profile2ActionRepository.findByIdProfileId(1L)).thenReturn(List.of(p2a));

        ProfileDTO result = profileService.findById(1L);

        assertThat(result.id()).isEqualTo(1L);
        assertThat(result.name()).isEqualTo("ADMIN");
        assertThat(result.actionIds()).containsExactly(5L);
    }

    @Test
    @DisplayName("findById: non-existent profile throws EntityNotFoundException")
    void findById_nonExistent_throwsEntityNotFoundException() {
        when(profileRepository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> profileService.findById(999L))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessageContaining("Profile");
    }

    // --- findByCriteria ---

    @Test
    @DisplayName("findByCriteria: returns paginated profiles")
    void findByCriteria_returnsPagedProfiles() {
        Profile profile = createProfileEntity(1L, "ADMIN", "Admin");
        Pageable pageable = PageRequest.of(0, 10);
        Page<Profile> page = new PageImpl<>(List.of(profile), pageable, 1);

        when(profileRepository.findAll(ArgumentMatchers.<Specification<Profile>>any(), any(Pageable.class)))
                .thenReturn(page);
        when(profile2ActionRepository.findByIdProfileId(1L)).thenReturn(Collections.emptyList());

        ProfileCriteria criteria = new ProfileCriteria("ADMIN");
        criteria.setPageable(pageable);
        Page<ProfileDTO> result = profileService.findByCriteria(criteria);

        assertThat(result.getTotalElements()).isEqualTo(1);
        assertThat(result.getContent().getFirst().name()).isEqualTo("ADMIN");
    }

    // --- countByCriteria ---

    @Test
    @DisplayName("countByCriteria: returns count of matching profiles")
    void countByCriteria_returnsCount() {
        when(profileRepository.count(ArgumentMatchers.<Specification<Profile>>any())).thenReturn(5L);

        ProfileCriteria criteria = new ProfileCriteria("test");
        long count = profileService.countByCriteria(criteria);

        assertThat(count).isEqualTo(5L);
    }

    // --- update ---

    @Test
    @DisplayName("update: valid update changes name, description, and actions")
    void update_validUpdate_changesNameDescriptionActions() {
        Profile profile = createProfileEntity(1L, "OLD_NAME", "Old desc");
        when(profileRepository.findById(1L)).thenReturn(Optional.of(profile));
        when(profileRepository.existsByName("NEW_NAME")).thenReturn(false);
        when(profileRepository.save(any(Profile.class))).thenReturn(profile);
        doNothing().when(profile2ActionRepository).deleteByIdProfileId(1L);

        Action action = createActionEntity(10L);
        when(actionRepository.findById(10L)).thenReturn(Optional.of(action));
        when(profile2ActionRepository.save(any(Profile2Action.class))).thenReturn(new Profile2Action());

        ProfileDTO dto = new ProfileDTO(1L, "NEW_NAME", "New desc", List.of(10L), null, null, null);
        ProfileDTO result = profileService.update(1L, dto);

        assertThat(result.name()).isEqualTo("NEW_NAME");
        assertThat(result.actionIds()).containsExactly(10L);
        verify(profile2ActionRepository).deleteByIdProfileId(1L);
    }

    @Test
    @DisplayName("update: same name does not trigger uniqueness check")
    void update_sameName_noUniquenessCheck() {
        Profile profile = createProfileEntity(1L, "SAME_NAME", "desc");
        when(profileRepository.findById(1L)).thenReturn(Optional.of(profile));
        when(profileRepository.save(any(Profile.class))).thenReturn(profile);
        doNothing().when(profile2ActionRepository).deleteByIdProfileId(1L);

        ProfileDTO dto = new ProfileDTO(1L, "SAME_NAME", "new desc", List.of(), null, null, null);
        ProfileDTO result = profileService.update(1L, dto);

        assertThat(result.description()).isEqualTo("new desc");
        verify(profileRepository, never()).existsByName("SAME_NAME");
    }

    @Test
    @DisplayName("update: conflicting name throws DuplicateEntityException")
    void update_conflictingName_throwsDuplicateEntityException() {
        Profile profile = createProfileEntity(1L, "OLD_NAME", "desc");
        when(profileRepository.findById(1L)).thenReturn(Optional.of(profile));
        when(profileRepository.existsByName("TAKEN_NAME")).thenReturn(true);

        ProfileDTO dto = new ProfileDTO(1L, "TAKEN_NAME", "desc", List.of(), null, null, null);

        assertThatThrownBy(() -> profileService.update(1L, dto))
                .isInstanceOf(DuplicateEntityException.class)
                .hasMessageContaining("TAKEN_NAME");
    }

    @Test
    @DisplayName("update: non-existent profile throws EntityNotFoundException")
    void update_nonExistentProfile_throwsEntityNotFoundException() {
        when(profileRepository.findById(999L)).thenReturn(Optional.empty());

        ProfileDTO dto = new ProfileDTO(999L, "NAME", "desc", List.of(), null, null, null);

        assertThatThrownBy(() -> profileService.update(999L, dto))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessageContaining("Profile");
    }

    @Test
    @DisplayName("update: duplicate actions throws ValidationException")
    void update_duplicateActions_throwsValidationException() {
        ProfileDTO dto = new ProfileDTO(1L, "NAME", "desc", List.of(1L, 1L), null, null, null);

        assertThatThrownBy(() -> profileService.update(1L, dto))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("duplicates");
    }

    // --- delete ---

    @Test
    @DisplayName("delete: profile without users is deleted successfully")
    void delete_profileWithoutUsers_deletedSuccessfully() {
        Profile profile = createProfileEntity(1L, "ADMIN", "desc");
        profile.setUsers(Collections.emptyList());
        when(profileRepository.findById(1L)).thenReturn(Optional.of(profile));
        doNothing().when(profile2ActionRepository).deleteByIdProfileId(1L);

        profileService.delete(1L);

        verify(profile2ActionRepository).deleteByIdProfileId(1L);
        verify(profileRepository).delete(profile);
    }

    @Test
    @DisplayName("delete: profile with assigned users throws EntityInUseException")
    void delete_profileWithUsers_throwsEntityInUseException() {
        Profile profile = createProfileEntity(1L, "ADMIN", "desc");
        profile.setUsers(List.of(new User()));
        when(profileRepository.findById(1L)).thenReturn(Optional.of(profile));

        assertThatThrownBy(() -> profileService.delete(1L))
                .isInstanceOf(EntityInUseException.class)
                .hasMessageContaining("Profile");

        verify(profileRepository, never()).deleteById(any(Long.class));
    }

    @Test
    @DisplayName("delete: non-existent profile throws EntityNotFoundException")
    void delete_nonExistentProfile_throwsEntityNotFoundException() {
        when(profileRepository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> profileService.delete(999L))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessageContaining("Profile");
    }

    // --- findAllReferences ---

    @Test
    @DisplayName("findAllReferences: returns lightweight profile references sorted by name")
    void findAllReferences_returnsReferences() {
        Profile p1 = createProfileEntity(1L, "ADMIN", "Admin");
        Profile p2 = createProfileEntity(2L, "USER", "User");

        when(profileRepository.findAll(any(org.springframework.data.domain.Sort.class)))
                .thenReturn(List.of(p1, p2));

        var result = profileService.findAllReferences();

        assertThat(result).hasSize(2);
        assertThat(result.get(0).id()).isEqualTo(1L);
        assertThat(result.get(0).name()).isEqualTo("ADMIN");
        assertThat(result.get(1).name()).isEqualTo("USER");
    }

    // --- buildSpecification (name filter branch) ---

    @Test
    @DisplayName("findByCriteria: name filter builds a specification with the name predicate")
    void findByCriteria_nameFilter_buildsSpecification() {
        Pageable pageable = PageRequest.of(0, 10);
        Page<Profile> page = new PageImpl<>(Collections.emptyList(), pageable, 0);

        ArgumentCaptor<Specification<Profile>> specCaptor = ArgumentCaptor.captor();
        when(profileRepository.findAll(specCaptor.capture(), any(Pageable.class))).thenReturn(page);

        ProfileCriteria criteria = new ProfileCriteria("ADMIN");
        criteria.setPageable(pageable);
        profileService.findByCriteria(criteria);

        Predicate predicate = evaluateSpecification(specCaptor.getValue());
        assertThat(predicate).isNotNull();
    }

    @Test
    @DisplayName("findByCriteria: null criteria builds an empty specification")
    void findByCriteria_nullCriteria_buildsEmptySpecification() {
        Pageable pageable = PageRequest.of(0, 10);
        Page<Profile> page = new PageImpl<>(Collections.emptyList(), pageable, 0);

        ArgumentCaptor<Specification<Profile>> specCaptor = ArgumentCaptor.captor();
        when(profileRepository.findAll(specCaptor.capture(), any(Pageable.class))).thenReturn(page);

        ProfileCriteria criteria = new ProfileCriteria(null);
        criteria.setPageable(pageable);
        profileService.findByCriteria(criteria);

        Predicate predicate = evaluateSpecification(specCaptor.getValue());
        assertThat(predicate).isNotNull();
    }

    // --- SEC-07: segregation of duties (PROFILE_GRANT) ---

    @Test
    @DisplayName("create: granting actions without PROFILE_GRANT throws AccessDeniedException")
    void create_withActionsWithoutGrantAuthority_throwsAccessDenied() {
        authenticateWith("PROFILE_WRITE");
        ProfileDTO dto = new ProfileDTO(null, "EDITOR", "desc", List.of(10L), null, null, null);

        assertThatThrownBy(() -> profileService.create(dto))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("PROFILE_GRANT");

        verify(profileRepository, never()).save(any());
    }

    @Test
    @DisplayName("create: granting actions with PROFILE_GRANT succeeds")
    void create_withActionsWithGrantAuthority_succeeds() {
        authenticateWith("PROFILE_WRITE", "PROFILE_GRANT");
        ProfileDTO dto = new ProfileDTO(null, "EDITOR", "desc", List.of(10L), null, null, null);

        when(profileRepository.existsByName("EDITOR")).thenReturn(false);
        Profile savedProfile = createProfileEntity(2L, "EDITOR", "desc");
        when(profileRepository.save(any(Profile.class))).thenReturn(savedProfile);
        when(actionRepository.findById(10L)).thenReturn(Optional.of(createActionEntity(10L)));
        when(profile2ActionRepository.save(any(Profile2Action.class))).thenReturn(new Profile2Action());

        ProfileDTO result = profileService.create(dto);

        assertThat(result.actionIds()).containsExactly(10L);
    }

    @Test
    @DisplayName("update: changing actions without PROFILE_GRANT throws AccessDeniedException")
    void update_changingActionsWithoutGrantAuthority_throwsAccessDenied() {
        authenticateWith("PROFILE_WRITE");
        Profile profile = createProfileEntity(1L, "OLD_NAME", "desc");
        when(profileRepository.findById(1L)).thenReturn(Optional.of(profile));
        when(profile2ActionRepository.findByIdProfileId(1L)).thenReturn(Collections.emptyList());

        ProfileDTO dto = new ProfileDTO(1L, "OLD_NAME", "desc", List.of(10L), null, null, null);

        assertThatThrownBy(() -> profileService.update(1L, dto))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("PROFILE_GRANT");
    }

    @Test
    @DisplayName("update: editing name/description without touching actions requires no PROFILE_GRANT")
    void update_sameActionsWithoutGrantAuthority_succeeds() {
        authenticateWith("PROFILE_WRITE");
        Profile profile = createProfileEntity(1L, "OLD_NAME", "desc");
        when(profileRepository.findById(1L)).thenReturn(Optional.of(profile));
        when(profile2ActionRepository.findByIdProfileId(1L)).thenReturn(Collections.emptyList());
        when(profileRepository.save(any(Profile.class))).thenReturn(profile);
        doNothing().when(profile2ActionRepository).deleteByIdProfileId(1L);

        ProfileDTO dto = new ProfileDTO(1L, "OLD_NAME", "new desc", List.of(), null, null, null);

        ProfileDTO result = profileService.update(1L, dto);

        assertThat(result.description()).isEqualTo("new desc");
    }

    // --- Helper methods ---

    /**
     * Runs the given {@link Specification} against a mocked JPA Criteria API so the
     * lambdas inside
     * {@code buildSpecification} execute and their branches are covered.
     */
    @SuppressWarnings("unchecked")
    private Predicate evaluateSpecification(Specification<Profile> spec) {
        Root<Profile> root = mock(Root.class, RETURNS_DEEP_STUBS);
        CriteriaQuery<?> query = mock(CriteriaQuery.class);
        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        Predicate predicate = mock(Predicate.class);
        Path<Object> path = mock(Path.class);
        Expression<String> expression = mock(Expression.class);

        lenient().when(root.get(anyString())).thenReturn(path);
        lenient().when(cb.conjunction()).thenReturn(predicate);
        lenient().when(cb.lower(any())).thenReturn(expression);
        lenient().when(cb.like(any(), anyString())).thenReturn(predicate);
        lenient().when(cb.and(any(Predicate.class), any(Predicate.class))).thenReturn(predicate);

        return spec.toPredicate(root, query, cb);
    }

    private Profile createProfileEntity(Long id, String name, String description) {
        Profile profile = new Profile();
        profile.setId(id);
        profile.setName(name);
        profile.setDescription(description);
        profile.setUsers(Collections.emptyList());
        return profile;
    }

    private Action createActionEntity(Long id) {
        Action action = new Action();
        action.setId(id);
        action.setCode("ACTION_" + id);
        return action;
    }

    /**
     * Sets a programmatic authentication so {@link org.myorganization.template.core.security.GrantAuthorityChecker}
     * evaluates the given authorities (SEC-07).
     */
    private void authenticateWith(String... authorities) {
        List<SimpleGrantedAuthority> granted = Arrays.stream(authorities)
                .map(SimpleGrantedAuthority::new)
                .toList();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("admin", "n/a", granted));
    }
}
