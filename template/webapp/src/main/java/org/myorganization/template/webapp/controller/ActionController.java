package org.myorganization.template.webapp.controller;

import org.myorganization.template.core.helper.csv.CsvContext;
import org.myorganization.template.domain.dto.ActionDTO;
import org.myorganization.template.domain.enums.ActionType;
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
 * REST controller contract for action (permission) management.
 * <p>
 * Actions are read-only entities seeded via Liquibase. Only updates to name,
 * description and type are permitted. Creation and deletion are not allowed
 * and return 405 Method Not Allowed.
 */
@RequestMapping("/api/v1/administration/security/actions")
public interface ActionController {

    /**
     * Lists actions with pagination and optional filters.
     *
     * @param code     filter by action code (partial match)
     * @param name     filter by action name (partial match)
     * @param type     filter by action type
     * @param pageable pagination parameters (page, size, sort)
     * @return 200 OK with paginated action list
     */
    @GetMapping
    ResponseEntity<Page<ActionDTO>> findBy(
            @RequestParam(required = false) String code,
            @RequestParam(required = false) String name,
            @RequestParam(required = false) ActionType type,
            Pageable pageable);

    /**
     * Counts actions matching the given filters.
     *
     * @param code filter by action code (partial match)
     * @param name filter by action name (partial match)
     * @param type filter by action type
     * @return 200 OK with the total count
     */
    @GetMapping("/count")
    ResponseEntity<Long> countBy(
            @RequestParam(required = false) String code,
            @RequestParam(required = false) String name,
            @RequestParam(required = false) ActionType type);

    /**
     * Retrieves an action by its identifier.
     *
     * @param id the action identifier
     * @return 200 OK with the action, or 404 if not found
     */
    @GetMapping("/{id}")
    ResponseEntity<ActionDTO> findById(@PathVariable Long id);

    /**
     * Updates an existing action.
     *
     * @param id  the action identifier
     * @param dto the updated action data
     * @return 200 OK with the updated action
     */
    @PutMapping("/{id}")
    ResponseEntity<ActionDTO> update(@PathVariable Long id, @Valid @RequestBody ActionDTO dto);

    /**
     * Rejects action creation with 405 Method Not Allowed.
     *
     * @param dto ignored
     * @return 405 Method Not Allowed
     */
    @PostMapping
    ResponseEntity<ActionDTO> create(@RequestBody ActionDTO dto);

    /**
     * Rejects action deletion with 405 Method Not Allowed.
     *
     * @param id ignored
     * @return 405 Method Not Allowed
     */
    @DeleteMapping("/{id}")
    ResponseEntity<Void> delete(@PathVariable Long id);

    /**
     * Exports the records matching the filters as a CSV file (UTF-8 with BOM), with the headers in
     * the language of the user and dates in the user's time zone. Pagination is ignored; only the
     * sort is applied. The same filters and permissions as the list apply.
     *
     * @param code     filter by action code (partial match)
     * @param name     filter by action name (partial match)
     * @param type     filter by action type
     * @param pageable sort information (page and size are ignored)
     * @param ctx      export settings resolved from the {@code lang} and {@code timeZone} request parameters
     * @return 200 OK with the CSV file
     */
    @GetMapping("/export")
    ResponseEntity<byte[]> export(
            @RequestParam(required = false) String code,
            @RequestParam(required = false) String name,
            @RequestParam(required = false) ActionType type,
            Pageable pageable,
            CsvContext ctx);
}
