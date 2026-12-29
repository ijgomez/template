package org.myorganization.template.core.service;

import org.myorganization.template.core.helper.csv.CsvColumn;
import java.util.List;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Objects;

import org.myorganization.template.core.audit.Auditable;
import org.myorganization.template.core.helper.LikePatterns;
import org.myorganization.template.core.repository.ProfileRepository;
import org.myorganization.template.core.repository.RefreshTokenRepository;
import org.myorganization.template.core.repository.UserRepository;
import org.myorganization.template.core.security.GrantAuthorityChecker;
import org.myorganization.template.domain.criteria.UserCriteria;
import org.myorganization.template.domain.dto.UserDTO;
import org.myorganization.template.domain.entity.BaseEntity_;
import org.myorganization.template.domain.entity.Profile;
import org.myorganization.template.domain.entity.User;
import org.myorganization.template.domain.entity.User_;
import org.myorganization.template.domain.enums.AuditSection;
import org.myorganization.template.domain.enums.OperationType;
import org.myorganization.template.domain.exception.DuplicateEntityException;
import org.myorganization.template.domain.exception.EntityNotFoundException;
import org.myorganization.template.domain.exception.ValidationException;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.criteria.Expression;

/**
 * Service handling user management operations: CRUD, criteria-based search, and self-service profile update.
 */
@Service
public class UserService extends AbstractCriteriaService<User, UserDTO, UserCriteria> {

    private final UserRepository userRepository;
    private final ProfileRepository profileRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository userRepository,
                       ProfileRepository profileRepository,
                       RefreshTokenRepository refreshTokenRepository,
                       PasswordEncoder passwordEncoder) {
        super(userRepository);
        this.userRepository = userRepository;
        this.profileRepository = profileRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
    }

    /**
     * Creates a new user with an optional profile.
     * <p>
     * Validates unique username and hashes the password with BCrypt.
     *
     * @param dto the user data (id must be null)
     * @return the created user as DTO
     * @throws DuplicateEntityException if the username already exists
     * @throws ValidationException      if username or password is missing
     */
    @Transactional
    @Auditable(operationType = OperationType.CREATE, section = AuditSection.SECURITY, entityName = "User")
    public UserDTO create(UserDTO dto) {
        validateRequiredCredentials(dto);
        requireGrantWhenAssigningProfile(dto.profileId());

        if (userRepository.existsByUsername(dto.username())) {
            throw new DuplicateEntityException("User", User_.USERNAME, dto.username());
        }

        User user = new User();
        user.setUsername(dto.username());
        user.setPassword(passwordEncoder.encode(dto.password()));
        user.setFirstName(dto.firstName());
        user.setLastName(dto.lastName());
        user.setEmail(dto.email());

        if (dto.profileId() != null) {
            Profile profile = profileRepository.findById(dto.profileId())
                    .orElseThrow(() -> new EntityNotFoundException("Profile", dto.profileId()));
            user.setProfile(profile);
        }

        User savedUser = userRepository.save(user);

        return toDTO(savedUser);
    }

    /**
     * Finds a user by identifier.
     *
     * @param id the user identifier
     * @return the user as DTO
     * @throws EntityNotFoundException if no user exists with the given id
     */
    @Transactional(readOnly = true)
    public UserDTO findById(Long id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("User", id));
        return toDTO(user);
    }

    /**
     * Updates an existing user's data.
     * <p>
     * Updates: nombre, apellidos, email, perfil and the lock
     * state. When {@code dto.locked()} is {@code true} the account is blocked indefinitely;
     * when it is {@code false} the account is unblocked, clearing both the administrator
     * block and any pending temporary lock.
     * Does NOT update: username, password, lastAccess.
     *
     * @param id  the user identifier
     * @param dto the updated user data
     * @return the updated user as DTO
     * @throws EntityNotFoundException if no user exists with the given id
     */
    @Transactional
    @Auditable(operationType = OperationType.UPDATE, section = AuditSection.SECURITY, entityName = "User")
    public UserDTO update(Long id, UserDTO dto) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("User", id));

        requireGrantIfProfileChange(user, dto.profileId());

        user.setFirstName(dto.firstName());
        user.setLastName(dto.lastName());
        user.setEmail(dto.email());
        applyLockState(user, dto.locked());
        if (Boolean.TRUE.equals(dto.locked())) {
            // Blocking must end existing sessions: refresh tokens would otherwise keep renewing access.
            refreshTokenRepository.revokeAllByUser(user);
        }

        if (dto.profileId() != null) {
            Profile profile = profileRepository.findById(dto.profileId())
                    .orElseThrow(() -> new EntityNotFoundException("Profile", dto.profileId()));
            user.setProfile(profile);
        } else {
            user.setProfile(null);
        }

        User savedUser = userRepository.save(user);

        return toDTO(savedUser);
    }

    /**
     * Deletes a user by identifier.
     *
     * @param id the user identifier
     * @throws EntityNotFoundException if no user exists with the given id
     */
    @Transactional
    @Auditable(operationType = OperationType.DELETE, section = AuditSection.SECURITY, entityName = "User")
    public void delete(Long id) {
        if (!userRepository.existsById(id)) {
            throw new EntityNotFoundException("User", id);
        }
        refreshTokenRepository.deleteByUserId(id);
        userRepository.deleteById(id);
    }

    /**
     * Finds a user by their username.
     *
     * @param username the username to search for
     * @return the user as DTO
     * @throws EntityNotFoundException if no user exists with the given username
     */
    @Transactional(readOnly = true)
    public UserDTO findByUsername(String username) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new EntityNotFoundException("User not found with username: " + username));
        return toDTO(user);
    }

    /**
     * Self-service profile update. Only allows: nombre, apellidos, email.
     * <p>
     * Does NOT allow changes to profile.
     *
     * @param userId the authenticated user's identifier
     * @param dto    the updated user data (only firstName, lastName, email are applied)
     * @return the updated user as DTO
     * @throws EntityNotFoundException if no user exists with the given id
     */
    @Transactional
    public UserDTO updateProfile(Long userId, UserDTO dto) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new EntityNotFoundException("User", userId));

        user.setFirstName(dto.firstName());
        user.setLastName(dto.lastName());
        user.setEmail(dto.email());

        User savedUser = userRepository.save(user);
        return toDTO(savedUser);
    }

    // --- Private helpers ---

    /**
     * Segregación de funciones (SEC-07): asignar un perfil a un usuario equivale a
     * concederle los permisos de ese perfil, por lo que exige la autoridad
     * {@link GrantAuthorityChecker#USER_GRANT} además de {@code USER_WRITE}.
     *
     * @param profileId el perfil solicitado; {@code null} no concede nada
     */
    private void requireGrantWhenAssigningProfile(Long profileId) {
        if (profileId != null) {
            GrantAuthorityChecker.checkGrant(GrantAuthorityChecker.USER_GRANT);
        }
    }

    /**
     * Segregación de funciones (SEC-07): solo exige la autoridad
     * {@link GrantAuthorityChecker#USER_GRANT} si el perfil efectivamente cambia,
     * de modo que editar otros datos del usuario no requiere privilegios de concesión.
     *
     * @param user      el usuario actual
     * @param profileId el perfil solicitado
     */
    private void requireGrantIfProfileChange(User user, Long profileId) {
        Long currentProfileId = user.getProfile() != null ? user.getProfile().getId() : null;
        if (!Objects.equals(currentProfileId, profileId)) {
            GrantAuthorityChecker.checkGrant(GrantAuthorityChecker.USER_GRANT);
        }
    }

    /**
     * Defense-in-depth check for the credentials required on creation.
     * <p>
     * The controller enforces this via Bean Validation, but services are also
     * called from other code paths; guarding here avoids a
     * {@link NullPointerException}/500 when the username or password is missing.
     *
     * @param dto the user data
     * @throws ValidationException if username or password is missing
     */
    private void validateRequiredCredentials(UserDTO dto) {
        if (dto.username() == null) {
            throw new ValidationException("username is required");
        }
        if (dto.password() == null) {
            throw new ValidationException("password is required");
        }
    }

    /**
     * Applies the requested lock state to the account.
     * <p>
     * Blocking sets the administrator flag, which has no expiry. Unblocking clears both
     * that flag and any pending temporary lock, so a user locked after too many failed
     * logins can be released immediately. A {@code null} value (callers that do not manage
     * the lock state) leaves the account untouched.
     *
     * @param user   the user to update
     * @param locked the requested lock state, or {@code null} to leave it unchanged
     */
    private void applyLockState(User user, Boolean locked) {
        if (locked == null) {
            return;
        }
        user.setLocked(locked);
        if (!locked) {
            user.setLockedUntil(null);
            user.setFailedLoginAttempts(0);
        }
    }

    @Override
    protected Specification<User> buildSpecification(UserCriteria criteria) {
        Specification<User> spec = (root, query, cb) -> cb.conjunction();

        if (criteria.getUsername() != null && !criteria.getUsername().isBlank()) {
            spec = spec.and((root, query, cb) ->
                    LikePatterns.containsIgnoreCase(cb, root.get(User_.USERNAME), criteria.getUsername()));
        }

        if (criteria.getFirstName() != null && !criteria.getFirstName().isBlank()) {
            spec = spec.and((root, query, cb) ->
                    LikePatterns.containsIgnoreCase(cb, root.get(User_.FIRST_NAME), criteria.getFirstName()));
        }

        if (criteria.getLastName() != null && !criteria.getLastName().isBlank()) {
            spec = spec.and((root, query, cb) ->
                    LikePatterns.containsIgnoreCase(cb, root.get(User_.LAST_NAME), criteria.getLastName()));
        }

        if (criteria.getEmail() != null && !criteria.getEmail().isBlank()) {
            spec = spec.and((root, query, cb) ->
                    LikePatterns.containsIgnoreCase(cb, root.get(User_.EMAIL), criteria.getEmail()));
        }

        if (criteria.getProfileId() != null) {
            spec = spec.and((root, query, cb) ->
                    cb.equal(root.get(User_.PROFILE).get(BaseEntity_.ID), criteria.getProfileId()));
        }

        if (criteria.getLocked() != null) {
            spec = spec.and((root, query, cb) -> {
                OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
                Expression<Boolean> administratorLock = root.get(User_.LOCKED);
                Expression<OffsetDateTime> lockedUntil = root.get(User_.LOCKED_UNTIL);

                if (Boolean.TRUE.equals(criteria.getLocked())) {
                    return cb.or(
                            cb.isTrue(administratorLock),
                            cb.greaterThan(lockedUntil, now));
                }
                // Unlocked: no administrator lock and no active temporary lock window.
                return cb.and(
                        cb.isFalse(administratorLock),
                        cb.or(cb.isNull(lockedUntil), cb.lessThanOrEqualTo(lockedUntil, now)));
            });
        }

        return spec;
    }

    @Override
    protected List<CsvColumn<UserDTO>> csvColumns() {
        return List.of(
                CsvColumn.of("users.username", UserDTO::username),
                CsvColumn.of("users.firstName", UserDTO::firstName),
                CsvColumn.of("users.lastName", UserDTO::lastName),
                CsvColumn.of("users.email", UserDTO::email),
                CsvColumn.of("users.profile", UserDTO::profileName),
                CsvColumn.of("users.locked", u -> Boolean.TRUE.equals(u.locked())),
                CsvColumn.of("users.lastAccess", UserDTO::lastAccess));
    }

    @Override
    protected UserDTO toDTO(User user) {
        String profileName = user.getProfile() != null ? user.getProfile().getName() : null;
        Long profileId = user.getProfile() != null ? user.getProfile().getId() : null;

        return new UserDTO(
                user.getId(),
                user.getUsername(),
                null, // Never expose password
                user.getFirstName(),
                user.getLastName(),
                user.getEmail(),
                user.getLastAccess(),
                profileId,
                profileName,
                user.getCreatedAt(),
                user.getLastModifiedAt(),
                user.isCurrentlyLocked()
        );
    }
}
