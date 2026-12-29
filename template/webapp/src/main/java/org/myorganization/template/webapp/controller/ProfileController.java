package org.myorganization.template.webapp.controller;

import java.util.List;

import org.myorganization.template.core.helper.csv.CsvContext;
import org.myorganization.template.domain.dto.ProfileDTO;
import org.myorganization.template.domain.dto.ProfileRefDTO;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import jakarta.validation.Valid;

/**
 * REST controller for profile management.
 * <p>
 * Exposes CRUD endpoints for profiles at
 * {@code /api/v1/administration/security/profiles}.
 */
@RequestMapping("/api/v1/administration/security/profiles")
public interface ProfileController {

    /**
     * Returns a lightweight list of all profiles (id and name only) for selectors.
     * <p>
     * This endpoint requires only {@code USER_READ} authority, so users who can
     * view the user list can also load profile references for filtering.
     *
     * @return list of profile references sorted by name
     */
    @GetMapping("/references")
    ResponseEntity<List<ProfileRefDTO>> findAllReferences();

    /**
     * Lists profiles with pagination and optional filtering.
     *
     * @param name     optional filter by profile name (partial match)
     * @param pageable pagination parameters (page, size, sort)
     * @return a page of ProfileDTO
     */
    @GetMapping
    ResponseEntity<Page<ProfileDTO>> findBy(
            @RequestParam(required = false) String name,
            Pageable pageable);

    /**
     * Counts profiles matching the given filter criteria.
     *
     * @param name optional filter by profile name (partial match)
     * @return the total count of matching profiles
     */
    @GetMapping("/count")
    ResponseEntity<Long> countBy(@RequestParam(required = false) String name);

    /**
     * Creates a new profile.
     *
     * @param dto the profile data (id must be null)
     * @return 201 Created with the created ProfileDTO
     */
    @PostMapping
    ResponseEntity<ProfileDTO> create(@Valid @RequestBody ProfileDTO dto);

    /**
     * Retrieves a profile by its identifier.
     *
     * @param id the profile identifier
     * @return the ProfileDTO
     */
    @GetMapping("/{id}")
    ResponseEntity<ProfileDTO> findById(@PathVariable Long id);

    /**
     * Updates an existing profile.
     *
     * @param id  the profile identifier
     * @param dto the updated profile data
     * @return the updated ProfileDTO
     */
    @PutMapping("/{id}")
    ResponseEntity<ProfileDTO> update(@PathVariable Long id, @Valid @RequestBody ProfileDTO dto);

    /**
     * Deletes a profile by its identifier.
     *
     * @param id the profile identifier
     * @return 204 No Content
     */
    @DeleteMapping("/{id}")
    ResponseEntity<Void> delete(@PathVariable Long id);

    /**
     * Exports the records matching the filters as a CSV file (UTF-8 with BOM), with the headers in
     * the language of the user and dates in the user's time zone. Pagination is ignored; only the
     * sort is applied. The same filters and permissions as the list apply.
     *
     * @param name     optional filter by profile name (partial match)
     * @param pageable sort information (page and size are ignored)
     * @param ctx      export settings resolved from the {@code lang} and {@code timeZone} request parameters
     * @return 200 OK with the CSV file
     */
    @GetMapping("/export")
    ResponseEntity<byte[]> export(
            @RequestParam(required = false) String name,
            Pageable pageable,
            CsvContext ctx);
}
