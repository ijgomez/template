package org.myorganization.template.webapp.controller;

import java.util.Set;

import org.myorganization.template.webapp.security.AuthenticatedUser;
import org.myorganization.template.core.helper.csv.CsvContext;
import org.myorganization.template.core.helper.SortWhitelist;
import org.myorganization.template.core.service.UserService;
import org.myorganization.template.domain.criteria.UserCriteria;
import org.myorganization.template.domain.dto.UserDTO;
import org.myorganization.template.domain.entity.BaseEntity_;
import org.myorganization.template.domain.entity.Profile_;
import org.myorganization.template.domain.entity.User_;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

/**
 * REST controller implementation of {@link UserController}.
 */
@RestController
@RequiredArgsConstructor
public class UserControllerImpl implements UserController {

    private static final String PROFILE_NAME_PATH = User_.PROFILE + "." + Profile_.NAME;
    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of(
    		BaseEntity_.ID, User_.USERNAME, User_.FIRST_NAME, User_.LAST_NAME, User_.EMAIL, User_.LAST_ACCESS,
            BaseEntity_.CREATED_AT, BaseEntity_.LAST_MODIFIED_AT, PROFILE_NAME_PATH);
    /** UI sort key that is not an entity property. */
    private static final java.util.Map<String, String> SORT_ALIASES = java.util.Map.of("profileName", PROFILE_NAME_PATH);

    private final UserService userService;


    @Override
    public ResponseEntity<Page<UserDTO>> findBy(
            String username,
            String firstName,
            String lastName,
            String email,
            Long profileId,
            Boolean locked,
            Pageable pageable) {

        UserCriteria criteria = new UserCriteria(username, firstName, lastName, email, profileId, locked);
        criteria.setLoggedUsername(AuthenticatedUser.username());

        criteria.setPageable(SortWhitelist.restrict(pageable, ALLOWED_SORT_FIELDS, SORT_ALIASES));
        Page<UserDTO> page = userService.findByCriteria(criteria);
        return ResponseEntity.ok(page);
    }

    @Override
    public ResponseEntity<Long> countBy(
            String username,
            String firstName,
            String lastName,
            String email,
            Long profileId,
            Boolean locked) {

        UserCriteria criteria = new UserCriteria(username, firstName, lastName, email, profileId, locked);
        criteria.setLoggedUsername(AuthenticatedUser.username());
        long count = userService.countByCriteria(criteria);
        return ResponseEntity.ok(count);
    }

    @Override
    public ResponseEntity<UserDTO> create(UserDTO dto) {
        UserDTO created = userService.create(dto);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @Override
    public ResponseEntity<UserDTO> findById(Long id) {
        UserDTO user = userService.findById(id);
        return ResponseEntity.ok(user);
    }

    @Override
    public ResponseEntity<UserDTO> update(Long id, UserDTO dto) {
        UserDTO updated = userService.update(id, dto);
        return ResponseEntity.ok(updated);
    }

    @Override
    public ResponseEntity<Void> delete(Long id) {
        userService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @Override
    public ResponseEntity<UserDTO> getMyProfile() {
        String username = getAuthenticatedUsername();
        UserDTO user = userService.findByUsername(username);
        return ResponseEntity.ok(user);
    }

    @Override
    public ResponseEntity<UserDTO> updateMyProfile(UserDTO dto) {
        String username = getAuthenticatedUsername();
        UserDTO currentUser = userService.findByUsername(username);
        UserDTO updated = userService.updateProfile(currentUser.id(), dto);
        return ResponseEntity.ok(updated);
    }

    /**
     * Extracts the authenticated username from the Spring Security context.
     *
     * @return the authenticated username
     */
    private String getAuthenticatedUsername() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            throw new AuthenticationCredentialsNotFoundException("No authenticated user in security context");
        }
        return authentication.getName();
    }

    @Override
    public ResponseEntity<byte[]> export(
            String username,
            String firstName,
            String lastName,
            String email,
            Long profileId,
            Boolean locked,
            Pageable pageable,
            CsvContext ctx) {
        UserCriteria criteria = new UserCriteria(username, firstName, lastName, email, profileId, locked);
        criteria.setLoggedUsername(AuthenticatedUser.username());
        criteria.setPageable(SortWhitelist.restrict(pageable, ALLOWED_SORT_FIELDS, SORT_ALIASES));
        return CsvResponse.of(userService.exportCsv(criteria, ctx), "users");
    }
}
