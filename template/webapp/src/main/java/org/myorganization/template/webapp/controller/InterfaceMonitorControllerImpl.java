package org.myorganization.template.webapp.controller;

import java.time.OffsetDateTime;
import java.util.Set;

import org.myorganization.template.core.helper.SortWhitelist;
import org.myorganization.template.core.service.InterfaceService;
import org.myorganization.template.domain.criteria.InterfaceLogCriteria;
import org.myorganization.template.domain.dto.InterfaceLogDTO;
import org.myorganization.template.domain.entity.InterfaceLog_;
import org.myorganization.template.domain.enums.InterfaceLogStatus;
import org.myorganization.template.domain.enums.InterfaceOperationType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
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

    private final InterfaceService interfaceService;

    @Override
    public ResponseEntity<Page<InterfaceLogDTO>> findLogs(
            int page,
            int size,
            OffsetDateTime fromDate,
            OffsetDateTime toDate,
            InterfaceOperationType operationType,
            String interfaceName,
            InterfaceLogStatus status,
            String sort) {

        InterfaceLogCriteria criteria = new InterfaceLogCriteria(fromDate, toDate, operationType, interfaceName, status);
        Pageable pageable = SortWhitelist.buildPageable(page, size, sort, ALLOWED_LOG_SORT_FIELDS);
        Page<InterfaceLogDTO> result = interfaceService.findLogsByCriteria(criteria, pageable);
        return ResponseEntity.ok(result);
    }

    @Override
    public ResponseEntity<Long> countLogs(
            OffsetDateTime fromDate,
            OffsetDateTime toDate,
            InterfaceOperationType operationType,
            String interfaceName,
            InterfaceLogStatus status) {

        InterfaceLogCriteria criteria = new InterfaceLogCriteria(fromDate, toDate, operationType, interfaceName, status);
        long total = interfaceService.countLogsByCriteria(criteria);
        return ResponseEntity.ok(total);
    }

    @Override
    public ResponseEntity<InterfaceLogDTO> findLogById(Long id) {
        InterfaceLogDTO dto = interfaceService.findLogById(id);
        return ResponseEntity.ok(dto);
    }

}
