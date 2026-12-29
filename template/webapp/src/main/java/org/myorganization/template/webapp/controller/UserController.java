package org.myorganization.template.webapp.controller;

import org.myorganization.template.core.helper.csv.CsvContext;
import org.myorganization.template.domain.dto.UserDTO;
import org.myorganization.template.domain.validation.ValidationGroups;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import jakarta.validation.groups.Default;
import jakarta.validation.Valid;

/**
 * REST controller for user management operations.
 * <p>
 * Exposes CRUD endpoints for user administration and self-service profile endpoints
 * for the authenticated user ({@code /me}).
 */
@RequestMapping("/api/v1/administration/security/users")
public interface UserController {

    /**
     * Lists users with pagination and optional filters.
     *
     * @param username  filter by username (partial match)
     * @param firstName filter by first name (partial match)
     * @param lastName  filter by last name (partial match)
     * @param email     filter by email (partial match)
     * @param profileId filter by profile identifier
     * @param locked    filter by lock state (true: locked only, false: unlocked only)
     * @param pageable  pagination parameters (page, size, sort)
     * @return 200 OK with paginated user list
     */
    @GetMapping
    ResponseEntity<Page<UserDTO>> findBy(
            @RequestParam(required = false) String username,
            @RequestParam(required = false) String firstName,
            @RequestParam(required = false) String lastName,
            @RequestParam(required = false) String email,
            @RequestParam(required = false) Long profileId,
            @RequestParam(required = false) Boolean locked,
            Pageable pageable);

    /**
     * Counts users matching the given filters.
     *
     * @param username  filter by username (partial match)
     * @param firstName filter by first name (partial match)
     * @param lastName  filter by last name (partial match)
     * @param email     filter by email (partial match)
     * @param profileId filter by profile identifier
     * @param locked    filter by lock state (true: locked only, false: unlocked only)
     * @return 200 OK with the total count
     */
    @GetMapping("/count")
    ResponseEntity<Long> countBy(
            @RequestParam(required = false) String username,
            @RequestParam(required = false) String firstName,
            @RequestParam(required = false) String lastName,
            @RequestParam(required = false) String email,
            @RequestParam(required = false) Long profileId,
            @RequestParam(required = false) Boolean locked);

    /**
     * Creates a new user.
     *
     * @param dto the user data (id must be null)
     * @return 201 Created with the created user
     */
    @PostMapping
    ResponseEntity<UserDTO> create(
            @Validated({Default.class, ValidationGroups.Create.class}) @RequestBody UserDTO dto);

    /**
     * Retrieves a user by identifier.
     *
     * @param id the user identifier
     * @return 200 OK with the user data
     */
    @GetMapping("/{id}")
    ResponseEntity<UserDTO> findById(@PathVariable Long id);

    /**
     * Updates an existing user.
     *
     * @param id  the user identifier
     * @param dto the updated user data
     * @return 200 OK with the updated user
     */
    @PutMapping("/{id}")
    ResponseEntity<UserDTO> update(@PathVariable Long id, @Valid @RequestBody UserDTO dto);

    /**
     * Deletes a user by identifier.
     *
     * @param id the user identifier
     * @return 204 No Content
     */
    @DeleteMapping("/{id}")
    ResponseEntity<Void> delete(@PathVariable Long id);

    /**
     * Retrieves the authenticated user's profile.
     *
     * @return 200 OK with the current user's data
     */
    @GetMapping("/me")
    ResponseEntity<UserDTO> getMyProfile();

    /**
     * Updates the authenticated user's profile (nombre, apellidos, email only).
     *
     * @param dto the updated profile data
     * @return 200 OK with the updated user data
     */
    @PutMapping("/me")
    ResponseEntity<UserDTO> updateMyProfile(@Valid @RequestBody UserDTO dto);

    /**
     * Exports the records matching the filters as a CSV file (UTF-8 with BOM), with the headers in
     * the language of the user and dates in the user's time zone. Pagination is ignored; only the
     * sort is applied. The same filters and permissions as the list apply.
     *
     * @param username  filter by username (partial match)
     * @param firstName filter by first name (partial match)
     * @param lastName  filter by last name (partial match)
     * @param email     filter by email (partial match)
     * @param profileId filter by profile identifier
     * @param locked    filter by lock state (true: locked only, false: unlocked only)
     * @param pageable sort information (page and size are ignored)
     * @param ctx      export settings resolved from the {@code lang} and {@code timeZone} request parameters
     * @return 200 OK with the CSV file
     */
    @GetMapping("/export")
    ResponseEntity<byte[]> export(
            @RequestParam(required = false) String username,
            @RequestParam(required = false) String firstName,
            @RequestParam(required = false) String lastName,
            @RequestParam(required = false) String email,
            @RequestParam(required = false) Long profileId,
            @RequestParam(required = false) Boolean locked,
            Pageable pageable,
            CsvContext ctx);
}
