package org.myorganization.template.core.service;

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
     * @param criteria the filter criteria (fecha, tipo operación, interfaz, status)
     * @param pageable the pagination information
     * @return a page of interface log DTOs
     */
    @Transactional(readOnly = true)
    public Page<InterfaceLogDTO> findLogsByCriteria(InterfaceLogCriteria criteria, Pageable pageable) {
        Specification<InterfaceLog> spec = buildSpecification(criteria);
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

        if (criteria.fromDate() != null) {
            spec = spec.and((root, query, cb) ->
                    cb.greaterThanOrEqualTo(root.get(InterfaceLog_.TIMESTAMP), criteria.fromDate()));
        }

        if (criteria.toDate() != null) {
            spec = spec.and((root, query, cb) ->
                    cb.lessThan(root.get(InterfaceLog_.TIMESTAMP), criteria.toDate()));
        }

        if (criteria.operationType() != null) {
            spec = spec.and((root, query, cb) ->
                    cb.equal(root.get(InterfaceLog_.OPERATION_TYPE), criteria.operationType()));
        }

        if (criteria.interfaceName() != null && !criteria.interfaceName().isBlank()) {
            spec = spec.and((root, query, cb) ->
                    cb.equal(root.get(InterfaceLog_.INTERFACE_NAME), criteria.interfaceName()));
        }

        if (criteria.status() != null) {
            spec = spec.and((root, query, cb) ->
                    cb.equal(root.get(InterfaceLog_.STATUS), criteria.status()));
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
}
