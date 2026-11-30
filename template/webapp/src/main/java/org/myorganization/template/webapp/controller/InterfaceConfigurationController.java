package org.myorganization.template.webapp.controller;

import java.util.List;

import org.myorganization.template.domain.dto.InterfaceDTO;
import org.myorganization.template.domain.enums.InterfaceStatus;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * REST controller contract for interface configuration (read-only).
 * <p>
 * Provides endpoints for listing, searching and retrieving the configured
 * interfaces. No CUD operations are exposed via API.
 */
@RequestMapping("/api/v1/interfaces/configuration")
public interface InterfaceConfigurationController {

    /**
     * Lists all interfaces with their current status.
     *
     * @return 200 OK with the list of interfaces
     */
    @GetMapping
    ResponseEntity<List<InterfaceDTO>> findAll();

    /**
     * Searches interfaces with pagination and optional filters.
     *
     * @param page     zero-indexed page number
     * @param size     page size
     * @param name     filter by interface name (partial, case-insensitive)
     * @param protocol filter by protocol (partial, case-insensitive)
     * @param status   filter by interface status
     * @param sort     sort string "field,direction" (e.g. "name,asc")
     * @return 200 OK with the paginated interface list
     */
    @GetMapping("/search")
    ResponseEntity<Page<InterfaceDTO>> findByCriteria(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String name,
            @RequestParam(required = false) String protocol,
            @RequestParam(required = false) InterfaceStatus status,
            @RequestParam(required = false) String sort);

    /**
     * Retrieves an interface by its identifier.
     *
     * @param id the interface identifier
     * @return 200 OK with the interface detail, or 404 if not found
     */
    @GetMapping("/{id}")
    ResponseEntity<InterfaceDTO> findById(@PathVariable Long id);

}
