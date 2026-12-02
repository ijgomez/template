package org.myorganization.template.core.service;

import org.myorganization.template.core.helper.LikePatterns;
import org.myorganization.template.core.repository.InterfaceRepository;
import org.myorganization.template.domain.criteria.InterfaceCriteria;
import org.myorganization.template.domain.dto.InterfaceDTO;
import org.myorganization.template.domain.entity.Interface;
import org.myorganization.template.domain.entity.Interface_;
import org.myorganization.template.domain.exception.EntityNotFoundException;
import org.myorganization.template.domain.exception.MethodNotAllowedException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * Service for interface configuration (read-only).
 * <p>
 * Interfaces are managed externally; this service exposes only GET operations.
 * CUD operations on interfaces throw {@link MethodNotAllowedException}.
 */
@Service
@RequiredArgsConstructor
public class InterfaceConfigurationService {

    private final InterfaceRepository interfaceRepository;

    /**
     * Finds interfaces matching the given criteria with pagination.
     *
     * @param criteria the filter criteria (name, protocol, status) and pageable
     * @return a page of interface DTOs
     */
    @Transactional(readOnly = true)
    public Page<InterfaceDTO> findByCriteria(InterfaceCriteria criteria) {
        Specification<Interface> spec = buildSpecification(criteria);
        Pageable pageable = criteria.getPageable() != null ? criteria.getPageable() : Pageable.unpaged();
        return interfaceRepository.findAll(spec, pageable).map(this::toDTO);
    }

    /**
     * Finds an interface by its identifier.
     *
     * @param id the interface identifier
     * @return the interface as a DTO
     * @throws EntityNotFoundException if no interface exists with the given id
     */
    @Transactional(readOnly = true)
    public InterfaceDTO findById(Long id) {
        Interface entity = interfaceRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Interface", id));
        return toDTO(entity);
    }

    /**
     * Rejects interface creation. Interfaces are managed externally.
     *
     * @param dto ignored
     * @throws MethodNotAllowedException always
     */
    public InterfaceDTO create(InterfaceDTO dto) {
        throw new MethodNotAllowedException("Interface creation is not allowed via API. Interfaces are managed externally.");
    }

    /**
     * Rejects interface update. Interfaces are read-only via API.
     *
     * @param id  ignored
     * @param dto ignored
     * @throws MethodNotAllowedException always
     */
    public InterfaceDTO update(Long id, InterfaceDTO dto) {
        throw new MethodNotAllowedException("Interface update is not allowed via API. Interfaces are managed externally.");
    }

    /**
     * Rejects interface deletion. Interfaces are read-only via API.
     *
     * @param id ignored
     * @throws MethodNotAllowedException always
     */
    public void delete(Long id) {
        throw new MethodNotAllowedException("Interface deletion is not allowed via API. Interfaces are managed externally.");
    }

    private Specification<Interface> buildSpecification(InterfaceCriteria criteria) {
        Specification<Interface> spec = (root, query, cb) -> cb.conjunction();

        if (criteria.getName() != null && !criteria.getName().isBlank()) {
            String name = criteria.getName().trim();
            spec = spec.and((root, query, cb) -> LikePatterns.containsIgnoreCase(cb, root.get(Interface_.NAME), name));
        }

        if (criteria.getProtocol() != null && !criteria.getProtocol().isBlank()) {
            String protocol = criteria.getProtocol().trim();
            spec = spec.and((root, query, cb) -> LikePatterns.containsIgnoreCase(cb, root.get(Interface_.PROTOCOL), protocol));
        }

        if (criteria.getStatus() != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get(Interface_.STATUS), criteria.getStatus()));
        }

        return spec;
    }

    private InterfaceDTO toDTO(Interface entity) {
        return new InterfaceDTO(
                entity.getId(),
                entity.getName(),
                entity.getDescription(),
                entity.getUrl(),
                entity.getProtocol(),
                entity.getStatus(),
                entity.getCheckFrequency(),
                entity.getCreatedAt(),
                entity.getLastModifiedAt()
        );
    }
}
