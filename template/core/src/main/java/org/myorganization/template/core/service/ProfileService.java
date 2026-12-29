package org.myorganization.template.core.service;

import org.myorganization.template.core.helper.csv.CsvColumn;

import org.myorganization.template.domain.enums.OperationType;
import org.myorganization.template.domain.enums.AuditSection;
import org.myorganization.template.core.audit.AuditDetailContext;
import org.myorganization.template.core.audit.Auditable;
import org.myorganization.template.core.helper.LikePatterns;

import java.util.HashSet;
import java.util.TreeSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.myorganization.template.core.repository.ActionRepository;
import org.myorganization.template.core.repository.Profile2ActionRepository;
import org.myorganization.template.core.repository.Profile2ReportRepository;
import org.myorganization.template.core.repository.ProfileRepository;
import org.myorganization.template.core.repository.ReportRepository;
import org.myorganization.template.core.security.GrantAuthorityChecker;
import org.myorganization.template.domain.criteria.ProfileCriteria;
import org.myorganization.template.domain.dto.ProfileDTO;
import org.myorganization.template.domain.dto.ProfileRefDTO;
import org.myorganization.template.domain.entity.Action;
import org.myorganization.template.domain.entity.Profile;
import org.myorganization.template.domain.entity.Profile2Action;
import org.myorganization.template.domain.entity.Profile2Report;
import org.myorganization.template.domain.entity.Report;
import org.myorganization.template.domain.entity.Profile_;
import org.myorganization.template.domain.exception.DuplicateEntityException;
import org.myorganization.template.domain.exception.EntityInUseException;
import org.myorganization.template.domain.exception.EntityNotFoundException;
import org.myorganization.template.domain.exception.ValidationException;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service handling profile CRUD operations including action associations.
 */
@Service
public class ProfileService extends AbstractCriteriaService<Profile, ProfileDTO, ProfileCriteria> {

    private static final String ENTITY_NAME = "Profile";

    private final ProfileRepository profileRepository;
    private final Profile2ActionRepository profile2ActionRepository;
    private final ActionRepository actionRepository;
    private final Profile2ReportRepository profile2ReportRepository;
    private final ReportRepository reportRepository;

    public ProfileService(ProfileRepository profileRepository,
            Profile2ActionRepository profile2ActionRepository,
            ActionRepository actionRepository,
            Profile2ReportRepository profile2ReportRepository,
            ReportRepository reportRepository) {
        super(profileRepository);
        this.profileRepository = profileRepository;
        this.profile2ActionRepository = profile2ActionRepository;
        this.actionRepository = actionRepository;
        this.profile2ReportRepository = profile2ReportRepository;
        this.reportRepository = reportRepository;
    }

    /**
     * Creates a new profile with its associated actions.
     *
     * @param dto the profile data (id must be null)
     * @return the created ProfileDTO with generated id
     * @throws DuplicateEntityException if a profile with the same name already
     *                                  exists
     * @throws ValidationException      if the action list contains duplicates
     */
    @Transactional
    @Auditable(operationType = OperationType.CREATE, section = AuditSection.SECURITY, entityName = "Profile")
    public ProfileDTO create(ProfileDTO dto) {
        validateNoDuplicateActions(dto.actionIds());
        validateNoDuplicateReports(dto.reportIds());
        requireGrantWhenGranting(dto.actionIds());
        requireGrantWhenGrantingReports(dto.reportIds());

        if (profileRepository.existsByName(dto.name())) {
            throw new DuplicateEntityException(ENTITY_NAME, Profile_.NAME, dto.name());
        }

        Profile profile = new Profile();
        profile.setName(dto.name());
        profile.setDescription(dto.description());
        Profile savedProfile = profileRepository.save(profile);

        saveProfileActions(savedProfile, dto.actionIds());
        saveProfileReports(savedProfile, dto.reportIds());

        return toDTO(savedProfile, dto.actionIds(), dto.reportIds());
    }

    /**
     * Finds a profile by its identifier, including the list of assigned actions.
     *
     * @param id the profile identifier
     * @return the ProfileDTO
     * @throws EntityNotFoundException if the profile is not found
     */
    @Transactional(readOnly = true)
    public ProfileDTO findById(Long id) {
        Profile profile = profileRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(ENTITY_NAME, id));

        List<Long> actionIds = profile2ActionRepository.findByIdProfileId(id).stream()
                .map(p2a -> p2a.getId().getActionId())
                .toList();

        return toDTO(profile, actionIds, reportIdsOf(id));
    }

    /**
     * Updates an existing profile: name, description and action associations.
     *
     * @param id  the profile identifier
     * @param dto the updated profile data
     * @return the updated ProfileDTO
     * @throws EntityNotFoundException  if the profile is not found
     * @throws DuplicateEntityException if the new name conflicts with another
     *                                  profile
     * @throws ValidationException      if the action list contains duplicates
     */
    @Transactional
    @Auditable(operationType = OperationType.UPDATE, section = AuditSection.SECURITY, entityName = "Profile")
    public ProfileDTO update(Long id, ProfileDTO dto) {
        validateNoDuplicateActions(dto.actionIds());
        validateNoDuplicateReports(dto.reportIds());
        AuditDetailContext.clear();

        Profile profile = profileRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(ENTITY_NAME, id));

        requireGrantIfActionsChange(id, dto.actionIds());
        Set<Long> previousReportIds = currentReportIds(id);
        requireGrantIfReportsChange(previousReportIds, dto.reportIds());

        // Check name uniqueness only if the name has changed
        if (!profile.getName().equals(dto.name()) && profileRepository.existsByName(dto.name())) {
            throw new DuplicateEntityException(ENTITY_NAME, Profile_.NAME, dto.name());
        }

        profile.setName(dto.name());
        profile.setDescription(dto.description());
        Profile savedProfile = profileRepository.save(profile);

        // Replace action associations
        profile2ActionRepository.deleteByIdProfileId(id);
        profile2ActionRepository.flush();
        saveProfileActions(savedProfile, dto.actionIds());

        // Replace report associations
        profile2ReportRepository.deleteByIdProfileId(id);
        profile2ReportRepository.flush();
        saveProfileReports(savedProfile, dto.reportIds());

        AuditDetailContext.set(buildReportsAuditDetail(previousReportIds, dto.reportIds()));

        return toDTO(savedProfile, dto.actionIds(), dto.reportIds());
    }

    /**
     * Deletes a profile by its identifier.
     * Fails with 409 if the profile has assigned users.
     *
     * @param id the profile identifier
     * @throws EntityNotFoundException if the profile is not found
     * @throws EntityInUseException    if the profile has assigned users
     */
    @Transactional
    @Auditable(operationType = OperationType.DELETE, section = AuditSection.SECURITY, entityName = "Profile")
    public void delete(Long id) {
        Profile profile = profileRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(ENTITY_NAME, id));

        if (profile.getUsers() != null && !profile.getUsers().isEmpty()) {
            throw new EntityInUseException(ENTITY_NAME, id);
        }

        profile2ActionRepository.deleteByIdProfileId(id);
        profile2ReportRepository.deleteByIdProfileId(id);
        profileRepository.delete(profile);
    }

    /**
     * Returns a lightweight list of all profiles (id and name only), sorted by
     * name.
     * <p>
     * Intended for dropdown/selector usage where the full profile details are not
     * needed.
     *
     * @return list of profile references
     */
    @Transactional(readOnly = true)
    public List<ProfileRefDTO> findAllReferences() {
        return profileRepository.findAll(Sort.by(Sort.Direction.ASC, Profile_.NAME)).stream()
                .map(profile -> new ProfileRefDTO(profile.getId(), profile.getName()))
                .toList();
    }

    // --- Private helper methods ---

    private void validateNoDuplicateActions(List<Long> actionIds) {
        if (actionIds == null || actionIds.isEmpty()) {
            return;
        }
        Set<Long> uniqueIds = new HashSet<>(actionIds);
        if (uniqueIds.size() != actionIds.size()) {
            throw new ValidationException("The action list contains duplicates");
        }
    }

    /**
     * Conceder permisos a un perfil está segregado de administrar perfiles
     * (SEC-07): crear un perfil con acciones exige {@code PROFILE_GRANT}.
     */
    private void requireGrantWhenGranting(List<Long> actionIds) {
        if (actionIds != null && !actionIds.isEmpty()) {
            GrantAuthorityChecker.checkGrant(GrantAuthorityChecker.PROFILE_GRANT);
        }
    }

    /**
     * Conceder o revocar acciones de un perfil exige la autoridad
     * {@code PROFILE_GRANT} (SEC-07). Solo se comprueba cuando el conjunto
     * solicitado difiere del actual, de modo que editar nombre o descripción no
     * requiere el permiso.
     */
    private void requireGrantIfActionsChange(Long profileId, List<Long> actionIds) {
        Set<Long> requested = actionIds == null ? Set.of() : new HashSet<>(actionIds);
        if (!requested.equals(currentActionIds(profileId))) {
            GrantAuthorityChecker.checkGrant(GrantAuthorityChecker.PROFILE_GRANT);
        }
    }

    private Set<Long> currentActionIds(Long profileId) {
        return profile2ActionRepository.findByIdProfileId(profileId).stream()
                .map(p2a -> p2a.getId().getActionId())
                .collect(Collectors.toSet());
    }

    private void validateNoDuplicateReports(List<Long> reportIds) {
        if (reportIds == null || reportIds.isEmpty()) {
            return;
        }
        Set<Long> uniqueIds = new HashSet<>(reportIds);
        if (uniqueIds.size() != reportIds.size()) {
            throw new ValidationException("The report list contains duplicates");
        }
    }

    /** Creating a profile with reports requires {@code PROFILE_GRANT}. */
    private void requireGrantWhenGrantingReports(List<Long> reportIds) {
        if (reportIds != null && !reportIds.isEmpty()) {
            GrantAuthorityChecker.checkGrant(GrantAuthorityChecker.PROFILE_GRANT);
        }
    }

    /**
     * Granting or revoking reports requires {@code PROFILE_GRANT} only when the
     * requested set differs from the current one.
     */
    private void requireGrantIfReportsChange(Set<Long> currentReportIds, List<Long> reportIds) {
        Set<Long> requested = reportIds == null ? Set.of() : new HashSet<>(reportIds);
        if (!requested.equals(currentReportIds)) {
            GrantAuthorityChecker.checkGrant(GrantAuthorityChecker.PROFILE_GRANT);
        }
    }

    private Set<Long> currentReportIds(Long profileId) {
        return profile2ReportRepository.findByIdProfileId(profileId).stream()
                .map(p2r -> p2r.getId().getReportId())
                .collect(Collectors.toSet());
    }

    private List<Long> reportIdsOf(Long profileId) {
        return profile2ReportRepository.findByIdProfileId(profileId).stream()
                .map(p2r -> p2r.getId().getReportId())
                .toList();
    }

    private void saveProfileReports(Profile profile, List<Long> reportIds) {
        if (reportIds == null || reportIds.isEmpty()) {
            return;
        }
        for (Long reportId : reportIds) {
            Report report = reportRepository.findById(reportId)
                    .orElseThrow(() -> new EntityNotFoundException("Report", reportId));
            profile2ReportRepository.save(new Profile2Report(profile, report));
        }
    }

    private String buildReportsAuditDetail(Set<Long> previous, List<Long> requestedIds) {
        Set<Long> requested = requestedIds == null ? Set.of() : new HashSet<>(requestedIds);
        Set<Long> added = new TreeSet<>(requested);
        added.removeAll(previous);
        Set<Long> removed = new TreeSet<>(previous);
        removed.removeAll(requested);
        if (added.isEmpty() && removed.isEmpty()) {
            return null;
        }
        return "Reports added: " + added + "; removed: " + removed;
    }

    private void saveProfileActions(Profile profile, List<Long> actionIds) {
        if (actionIds == null || actionIds.isEmpty()) {
            return;
        }
        for (Long actionId : actionIds) {
            Action action = actionRepository.findById(actionId)
                    .orElseThrow(() -> new EntityNotFoundException("Action", actionId));
            Profile2Action p2a = new Profile2Action(profile, action);
            profile2ActionRepository.save(p2a);
        }
    }

    @Override
    protected Specification<Profile> buildSpecification(ProfileCriteria criteria) {
        Specification<Profile> spec = (root, query, cb) -> cb.conjunction();
        if (criteria != null && criteria.getName() != null && !criteria.getName().isBlank()) {
            spec = spec.and((root, query, cb) -> LikePatterns.containsIgnoreCase(cb, root.get(Profile_.NAME), criteria.getName()));
        }
        return spec;
    }

    @Override
    protected List<CsvColumn<ProfileDTO>> csvColumns() {
        java.util.Map<Long, String> actionCodes = actionRepository.findAll().stream()
                .collect(Collectors.toMap(a -> a.getId(), a -> a.getCode(), (a, b) -> a));
        return List.of(
                CsvColumn.of("profiles.name", ProfileDTO::name),
                CsvColumn.of("profiles.description", ProfileDTO::description),
                CsvColumn.of("profiles.actions", p -> p.actionIds().stream()
                        .map(id -> actionCodes.getOrDefault(id, String.valueOf(id)))
                        .collect(Collectors.joining("; "))),
                CsvColumn.of("profiles.createdAt", ProfileDTO::createdAt));
    }

    /**
     * Maps a profile to its DTO, loading its assigned action ids from the
     * profile2action table. Used by the inherited criteria-based read operations.
     *
     * @param profile the profile entity
     * @return the ProfileDTO including its action ids
     */
    @Override
    protected ProfileDTO toDTO(Profile profile) {
        List<Long> actionIds = profile2ActionRepository.findByIdProfileId(profile.getId()).stream()
                .map(p2a -> p2a.getId().getActionId())
                .toList();
        return toDTO(profile, actionIds, reportIdsOf(profile.getId()));
    }

    private ProfileDTO toDTO(Profile profile, List<Long> actionIds, List<Long> reportIds) {
        return new ProfileDTO(
                profile.getId(),
                profile.getName(),
                profile.getDescription(),
                actionIds != null ? actionIds : List.of(),
                reportIds != null ? reportIds : List.of(),
                profile.getCreatedAt(),
                profile.getLastModifiedAt());
    }
}
