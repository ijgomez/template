package org.myorganization.template.core.service;

import org.myorganization.template.core.helper.csv.CsvColumn;
import org.myorganization.template.core.helper.csv.CsvContext;
import org.myorganization.template.core.helper.csv.CsvExporter;
import org.springframework.data.domain.Sort;
import java.util.List;

import org.myorganization.template.core.repository.InterfaceLogRepository;
import org.myorganization.template.domain.criteria.InterfaceLogCriteria;
import org.myorganization.template.domain.dto.InterfaceLogDTO;
import org.myorganization.template.domain.entity.InterfaceLog;
import org.myorganization.template.domain.entity.InterfaceLog_;
import org.myorganization.template.domain.enums.InterfaceLogStatus;
import org.myorganization.template.domain.enums.InterfaceOperationType;
import org.myorganization.template.domain.exception.EntityNotFoundException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * Service for interface monitoring (read-only) and automatic operation logging.
 * <p>
 * Interface logs are append-only and immutable.
 */
@Service
@RequiredArgsConstructor
public class InterfaceMonitorService {

    private final InterfaceLogRepository interfaceLogRepository;

    /**
     * Finds interface logs matching the given criteria with pagination.
     *
     * @param criteria the filter criteria (fecha, tipo operación, interfaz, status) and pageable
     * @return a page of interface log DTOs
     */
    @Transactional(readOnly = true)
    public Page<InterfaceLogDTO> findLogsByCriteria(InterfaceLogCriteria criteria) {
        Specification<InterfaceLog> spec = buildSpecification(criteria);
        Pageable pageable = criteria.getPageable() != null ? criteria.getPageable() : Pageable.unpaged();
        return interfaceLogRepository.findAll(spec, pageable).map(this::toDTO);
    }

    /**
     * Counts interface logs matching the given criteria.
     *
     * @param criteria the filter criteria
     * @return the total count of matching logs
     */
    @Transactional(readOnly = true)
    public long countLogsByCriteria(InterfaceLogCriteria criteria) {
        Specification<InterfaceLog> spec = buildSpecification(criteria);
        return interfaceLogRepository.count(spec);
    }

    /**
     * Finds an interface log entry by its identifier.
     *
     * @param id the interface log identifier
     * @return the interface log as a DTO
     * @throws EntityNotFoundException if no log entry exists with the given id
     */
    @Transactional(readOnly = true)
    public InterfaceLogDTO findLogById(Long id) {
        InterfaceLog log = interfaceLogRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("InterfaceLog", id));
        return toDTO(log);
    }

    /**
     * Programmatically logs an interface operation. This method is used internally
     * by the system to record interface operations (append-only, immutable).
     *
     * @param operationType   the direction of the operation (IN or OUT)
     * @param interfaceName   the name of the interface involved
     * @param requestPayload  the request payload (nullable)
     * @param responsePayload the response payload (nullable)
     * @param status          the result status (SUCCESS or ERROR)
     */
    @Transactional
    public void logOperation(InterfaceOperationType operationType,
                             String interfaceName,
                             String requestPayload,
                             String responsePayload,
                             InterfaceLogStatus status) {
        InterfaceLog log = new InterfaceLog();
        log.setOperationType(operationType);
        log.setInterfaceName(interfaceName);
        log.setRequestPayload(requestPayload);
        log.setResponsePayload(responsePayload);
        log.setStatus(status);
        interfaceLogRepository.save(log);
    }

    private Specification<InterfaceLog> buildSpecification(InterfaceLogCriteria criteria) {
        Specification<InterfaceLog> spec = (root, query, cb) -> cb.conjunction();

        if (criteria.getFromDate() != null) {
            spec = spec.and((root, query, cb) ->
                    cb.greaterThanOrEqualTo(root.get(InterfaceLog_.TIMESTAMP), criteria.getFromDate()));
        }

        if (criteria.getToDate() != null) {
            spec = spec.and((root, query, cb) ->
                    cb.lessThan(root.get(InterfaceLog_.TIMESTAMP), criteria.getToDate()));
        }

        if (criteria.getOperationType() != null) {
            spec = spec.and((root, query, cb) ->
                    cb.equal(root.get(InterfaceLog_.OPERATION_TYPE), criteria.getOperationType()));
        }

        if (criteria.getInterfaceName() != null && !criteria.getInterfaceName().isBlank()) {
            spec = spec.and((root, query, cb) ->
                    cb.equal(root.get(InterfaceLog_.INTERFACE_NAME), criteria.getInterfaceName()));
        }

        if (criteria.getStatus() != null) {
            spec = spec.and((root, query, cb) ->
                    cb.equal(root.get(InterfaceLog_.STATUS), criteria.getStatus()));
        }

        return spec;
    }

    private InterfaceLogDTO toDTO(InterfaceLog log) {
        return new InterfaceLogDTO(
                log.getId(),
                log.getTimestamp(),
                log.getOperationType(),
                log.getInterfaceName(),
                log.getRequestPayload(),
                log.getResponsePayload(),
                log.getStatus()
        );
    }

    /**
     * Exports the interface logs matching the criteria as a CSV file. Pagination is ignored; only
     * the sorting of the criteria's pageable is kept.
     *
     * @param criteria the filter criteria
     * @param ctx      export settings (language, time zone, separator, row limit)
     * @return the CSV file content
     */
    @Transactional(readOnly = true)
    public byte[] exportLogsCsv(InterfaceLogCriteria criteria, CsvContext ctx) {
        CsvExporter.checkSize(interfaceLogRepository.count(buildSpecification(criteria)), ctx);
        Sort sort = criteria.getPageable() != null ? criteria.getPageable().getSort() : Sort.unsorted();
        List<InterfaceLogDTO> rows = interfaceLogRepository.findAll(buildSpecification(criteria), sort).stream()
                .map(this::toDTO)
                .toList();
        return CsvExporter.write(rows, List.of(
                CsvColumn.<InterfaceLogDTO>of("interfaceLog.timestamp", InterfaceLogDTO::timestamp),
                CsvColumn.<InterfaceLogDTO>of("interfaceLog.operationType", InterfaceLogDTO::operationType),
                CsvColumn.<InterfaceLogDTO>of("interfaceLog.interfaceName", InterfaceLogDTO::interfaceName),
                CsvColumn.<InterfaceLogDTO>of("interfaceLog.status", InterfaceLogDTO::status)), ctx);
    }
}
