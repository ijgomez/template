package org.myorganization.template.webapp.controller;

import java.util.List;
import java.util.Set;

import org.myorganization.template.core.helper.SortWhitelist;
import org.myorganization.template.core.service.InterfaceService;
import org.myorganization.template.domain.criteria.InterfaceCriteria;
import org.myorganization.template.domain.dto.InterfaceDTO;
import org.myorganization.template.domain.entity.BaseEntity_;
import org.myorganization.template.domain.entity.Interface_;
import org.myorganization.template.domain.enums.InterfaceStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

/**
 * REST controller implementation for interface configuration (read-only).
 * <p>
 * Exposes GET endpoints for the interface configuration. No CUD operations are
 * available; interfaces are managed externally.
 */
@RestController
@RequiredArgsConstructor
public class InterfaceConfigurationControllerImpl implements InterfaceConfigurationController {

    /** Fields on {@code Interface} that clients may use to sort the configuration listing (SEC-10). */
    private static final Set<String> ALLOWED_SORT_FIELDS =
            Set.of(BaseEntity_.ID, Interface_.NAME, Interface_.DESCRIPTION, Interface_.URL, Interface_.PROTOCOL,
                    Interface_.STATUS, Interface_.CHECK_FREQUENCY, BaseEntity_.CREATED_AT,
                    BaseEntity_.LAST_MODIFIED_AT);

    private final InterfaceService interfaceService;

    @Override
    public ResponseEntity<List<InterfaceDTO>> findAll() {
        List<InterfaceDTO> interfaces = interfaceService.findAll();
        return ResponseEntity.ok(interfaces);
    }

    @Override
    public ResponseEntity<Page<InterfaceDTO>> findByCriteria(
            int page,
            int size,
            String name,
            String protocol,
            InterfaceStatus status,
            String sort) {
        InterfaceCriteria criteria = new InterfaceCriteria(name, protocol, status);
        Pageable pageable = SortWhitelist.buildPageable(page, size, sort, ALLOWED_SORT_FIELDS);
        return ResponseEntity.ok(interfaceService.findByCriteria(criteria, pageable));
    }

    @Override
    public ResponseEntity<InterfaceDTO> findById(Long id) {
        InterfaceDTO dto = interfaceService.findById(id);
        return ResponseEntity.ok(dto);
    }

}
