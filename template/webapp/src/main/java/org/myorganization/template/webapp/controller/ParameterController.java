package org.myorganization.template.webapp.controller;

import org.myorganization.template.core.helper.csv.CsvContext;
import org.myorganization.template.domain.dto.ParameterDTO;
import org.myorganization.template.domain.enums.ParameterType;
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
 * REST controller for system parameter management.
 * <p>
 * Exposes CRUD endpoints for parameters under the administration module.
 * Parameters are identified by their unique code (String), not a numeric ID.
 */
@RequestMapping("/api/v1/administration/parameters")
public interface ParameterController {

    /**
     * Lists parameters with pagination and optional filters.
     *
     * @param code        optional filter by parameter code (partial match)
     * @param description optional filter by description (partial match)
     * @param type        optional filter by parameter type
     * @param pageable    pagination information (page, size, sort)
     * @return 200 OK with paginated list of parameters
     */
    @GetMapping
    ResponseEntity<Page<ParameterDTO>> findBy(
            @RequestParam(required = false) String code,
            @RequestParam(required = false) String description,
            @RequestParam(required = false) ParameterType type,
            Pageable pageable);

    /**
     * Counts parameters matching the given filters.
     *
     * @param code        optional filter by parameter code (partial match)
     * @param description optional filter by description (partial match)
     * @param type        optional filter by parameter type
     * @return 200 OK with the total count
     */
    @GetMapping("/count")
    ResponseEntity<Long> countBy(
            @RequestParam(required = false) String code,
            @RequestParam(required = false) String description,
            @RequestParam(required = false) ParameterType type);

    /**
     * Creates a new system parameter.
     *
     * @param dto the parameter data (id must be null)
     * @return 201 Created with the created parameter
     */
    @PostMapping
    ResponseEntity<ParameterDTO> create(@Valid @RequestBody ParameterDTO dto);

    /**
     * Retrieves a single parameter by its code.
     *
     * @param code the parameter code
     * @return 200 OK with the parameter, or 404 if not found
     */
    @GetMapping("/{code}")
    ResponseEntity<ParameterDTO> findByCode(@PathVariable String code);

    /**
     * Updates an existing parameter identified by its code.
     *
     * @param code the parameter code
     * @param dto  the updated parameter data
     * @return 200 OK with the updated parameter, or 404 if not found
     */
    @PutMapping("/{code}")
    ResponseEntity<ParameterDTO> update(@PathVariable String code, @Valid @RequestBody ParameterDTO dto);

    /**
     * Deletes a parameter by its code.
     *
     * @param code the parameter code
     * @return 204 No Content on success, or 404 if not found
     */
    @DeleteMapping("/{code}")
    ResponseEntity<Void> delete(@PathVariable String code);

    /**
     * Exports the records matching the filters as a CSV file (UTF-8 with BOM), with the headers in
     * the language of the user and dates in the user's time zone. Pagination is ignored; only the
     * sort is applied. The same filters and permissions as the list apply.
     *
     * @param code        optional filter by parameter code (partial match)
     * @param description optional filter by description (partial match)
     * @param type        optional filter by parameter type
     * @param pageable sort information (page and size are ignored)
     * @param ctx      export settings resolved from the {@code lang} and {@code timeZone} request parameters
     * @return 200 OK with the CSV file
     */
    @GetMapping("/export")
    ResponseEntity<byte[]> export(
            @RequestParam(required = false) String code,
            @RequestParam(required = false) String description,
            @RequestParam(required = false) ParameterType type,
            Pageable pageable,
            CsvContext ctx);
}
