package org.myorganization.template.webapp.controller;

import org.myorganization.template.core.helper.csv.CsvContext;
import org.myorganization.template.domain.dto.ClusterBlockDTO;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * REST controller for cluster blocks administration (read-only).
 */
@RequestMapping("/api/v1/administration/cluster")
public interface ClusterBlockController {

    // =====================================================================
    // Block endpoints
    // =====================================================================

    /**
     * Lists cluster blocks with pagination and optional filters.
     *
     * @param name     optional filter by block name (partial match)
     * @param pageable pagination parameters (page, size, sort)
     * @return 200 OK with paginated block list
     */
    @GetMapping("/blocks")
    ResponseEntity<Page<ClusterBlockDTO>> findAllBlocks(
            @RequestParam(required = false) String name,
            Pageable pageable);

    /**
     * Counts cluster blocks matching the given filters.
     *
     * @param name optional filter by block name (partial match)
     * @return 200 OK with the total count
     */
    @GetMapping("/blocks/count")
    ResponseEntity<Long> countBlocks(@RequestParam(required = false) String name);

    /**
     * Retrieves a cluster block by its identifier.
     *
     * @param id the block identifier
     * @return 200 OK with the block, or 404 if not found
     */
    @GetMapping("/blocks/{id}")
    ResponseEntity<ClusterBlockDTO> findBlockById(@PathVariable Long id);

    /**
     * Exports the records matching the filters as a CSV file (UTF-8 with BOM), with the headers in
     * the language of the user and dates in the user's time zone. Pagination is ignored; only the
     * sort is applied. The same filters and permissions as the list apply.
     *
     * @param name     optional filter by block name (partial match)
     * @param pageable sort information (page and size are ignored)
     * @param ctx      export settings resolved from the {@code lang} and {@code timeZone} request parameters
     * @return 200 OK with the CSV file
     */
    @GetMapping("/blocks/export")
    ResponseEntity<byte[]> export(
            @RequestParam(required = false) String name,
            Pageable pageable,
            CsvContext ctx);
}
