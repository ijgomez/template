package org.myorganization.template.webapp.controller;

import java.time.OffsetDateTime;
import java.util.Set;

import org.myorganization.template.core.helper.csv.CsvContext;
import org.myorganization.template.webapp.security.AuthenticatedUser;
import org.myorganization.template.core.helper.SortWhitelist;
import org.myorganization.template.core.service.InterfaceMonitorService;
import org.myorganization.template.domain.criteria.InterfaceLogCriteria;
import org.myorganization.template.domain.dto.InterfaceLogDTO;
import org.myorganization.template.domain.entity.InterfaceLog_;
import org.myorganization.template.domain.enums.InterfaceLogStatus;
import org.myorganization.template.domain.enums.InterfaceOperationType;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

/**
 * REST controller implementation for interface operation log monitoring (read-only).
 * <p>
 * Exposes GET endpoints for operation logs. Logs are append-only; no CUD
 * operations are available.
 */
@RestController
@RequiredArgsConstructor
public class InterfaceMonitorControllerImpl implements InterfaceMonitorController {

    /** Fields on {@code InterfaceLog} that clients may use to sort the monitor listing (SEC-10). */
    private static final Set<String> ALLOWED_LOG_SORT_FIELDS =
            Set.of(InterfaceLog_.ID, InterfaceLog_.TIMESTAMP, InterfaceLog_.OPERATION_TYPE,
                    InterfaceLog_.INTERFACE_NAME, InterfaceLog_.REQUEST_PAYLOAD,
                    InterfaceLog_.RESPONSE_PAYLOAD, InterfaceLog_.STATUS);

    private final InterfaceMonitorService interfaceMonitorService;

    @Override
    public ResponseEntity<Page<InterfaceLogDTO>> findBy(
            int page,
            int size,
            OffsetDateTime fromDate,
            OffsetDateTime toDate,
            InterfaceOperationType operationType,
            String interfaceName,
            InterfaceLogStatus status,
            String sort) {

        InterfaceLogCriteria criteria = new InterfaceLogCriteria(fromDate, toDate, operationType, interfaceName, status);
        criteria.setLoggedUsername(AuthenticatedUser.username());
        criteria.setPageable(SortWhitelist.buildPageable(page, size, sort, ALLOWED_LOG_SORT_FIELDS));
        Page<InterfaceLogDTO> result = interfaceMonitorService.findLogsByCriteria(criteria);
        return ResponseEntity.ok(result);
    }

    @Override
    public ResponseEntity<Long> countBy(
            OffsetDateTime fromDate,
            OffsetDateTime toDate,
            InterfaceOperationType operationType,
            String interfaceName,
            InterfaceLogStatus status) {

        InterfaceLogCriteria criteria = new InterfaceLogCriteria(fromDate, toDate, operationType, interfaceName, status);
        criteria.setLoggedUsername(AuthenticatedUser.username());
        long total = interfaceMonitorService.countLogsByCriteria(criteria);
        return ResponseEntity.ok(total);
    }

    @Override
    public ResponseEntity<InterfaceLogDTO> findLogById(Long id) {
        InterfaceLogDTO dto = interfaceMonitorService.findLogById(id);
        return ResponseEntity.ok(dto);
    }

    @Override
    public ResponseEntity<byte[]> export(
            OffsetDateTime fromDate,
            OffsetDateTime toDate,
            InterfaceOperationType operationType,
            String interfaceName,
            InterfaceLogStatus status,
            String sort,
            CsvContext ctx) {
        InterfaceLogCriteria criteria = new InterfaceLogCriteria(fromDate, toDate, operationType, interfaceName, status);
        criteria.setLoggedUsername(AuthenticatedUser.username());
        criteria.setPageable(SortWhitelist.buildPageable(0, 1, sort, ALLOWED_LOG_SORT_FIELDS));
        return CsvResponse.of(interfaceMonitorService.exportLogsCsv(criteria, ctx), "interfaces_monitor");
    }
}
