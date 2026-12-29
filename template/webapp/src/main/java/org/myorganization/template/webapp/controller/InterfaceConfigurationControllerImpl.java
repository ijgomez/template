package org.myorganization.template.webapp.controller;

import java.util.Set;

import org.myorganization.template.webapp.security.AuthenticatedUser;
import org.myorganization.template.core.helper.csv.CsvContext;
import org.myorganization.template.core.helper.SortWhitelist;
import org.myorganization.template.core.service.InterfaceConfigurationService;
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

    private final InterfaceConfigurationService interfaceConfigurationService;

    @Override
    public ResponseEntity<Page<InterfaceDTO>> findBy(
            String name,
            String protocol,
            InterfaceStatus status,
            Pageable pageable) {
        InterfaceCriteria criteria = new InterfaceCriteria(name, protocol, status);
        criteria.setLoggedUsername(AuthenticatedUser.username());
        criteria.setPageable(SortWhitelist.restrict(pageable, ALLOWED_SORT_FIELDS));
        return ResponseEntity.ok(interfaceConfigurationService.findByCriteria(criteria));
    }

    @Override
    public ResponseEntity<InterfaceDTO> findById(Long id) {
        InterfaceDTO dto = interfaceConfigurationService.findById(id);
        return ResponseEntity.ok(dto);
    }

    @Override
    public ResponseEntity<byte[]> export(
            String name,
            String protocol,
            InterfaceStatus status,
            Pageable pageable,
            CsvContext ctx) {
        InterfaceCriteria criteria = new InterfaceCriteria(name, protocol, status);
        criteria.setLoggedUsername(AuthenticatedUser.username());
        criteria.setPageable(SortWhitelist.restrict(pageable, ALLOWED_SORT_FIELDS));
        return CsvResponse.of(interfaceConfigurationService.exportCsv(criteria, ctx), "interface-configurations");
    }
}
