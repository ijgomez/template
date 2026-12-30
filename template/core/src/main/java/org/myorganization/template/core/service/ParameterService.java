package org.myorganization.template.core.service;

import org.myorganization.template.core.helper.csv.CsvColumn;
import java.util.List;

import org.myorganization.template.domain.enums.OperationType;
import org.myorganization.template.domain.enums.AuditSection;
import org.myorganization.template.core.audit.Auditable;
import org.myorganization.template.core.config.CacheConfig;
import org.myorganization.template.core.helper.LikePatterns;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

import org.myorganization.template.core.repository.ParameterRepository;
import org.myorganization.template.domain.criteria.ParameterCriteria;
import org.myorganization.template.domain.dto.ParameterDTO;
import org.myorganization.template.domain.entity.Parameter;
import org.myorganization.template.domain.entity.Parameter_;
import org.myorganization.template.domain.enums.ParameterType;
import org.myorganization.template.domain.exception.DuplicateEntityException;
import org.myorganization.template.domain.exception.EntityNotFoundException;
import org.myorganization.template.domain.exception.ValidationException;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.Caching;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service for managing system parameters (CRUD operations).
 * <p>
 * Provides type-value validation ensuring that the parameter value
 * is compatible with its declared type (INTEGER, BOOLEAN, DATE, STRING).
 */
@Service
@Transactional
public class ParameterService extends AbstractCriteriaService<Parameter, ParameterDTO, ParameterCriteria> {

    private static final String ENTITY_NAME = "Parameter";

    private final ParameterRepository parameterRepository;

    public ParameterService(ParameterRepository parameterRepository) {
        super(parameterRepository);
        this.parameterRepository = parameterRepository;
    }

    /**
     * Creates a new system parameter.
     * <p>
     * Validates that the code is unique and that the value is compatible
     * with the declared type.
     *
     * @param dto the parameter data (id must be null)
     * @return the created parameter
     * @throws DuplicateEntityException if a parameter with the same code already exists
     * @throws ValidationException      if the value is incompatible with the type
     */
    @Auditable(operationType = OperationType.CREATE, section = AuditSection.SYSTEM, entityName = "Parameter")
    @CacheEvict(cacheNames = CacheConfig.PARAMETERS, key = "#dto.code()?.trim()", condition = "#dto.code() != null")
    public ParameterDTO create(ParameterDTO dto) {
        String normalizedCode = normalizeCode(dto.code());
        if (parameterRepository.existsByCode(normalizedCode)) {
            throw new DuplicateEntityException(ENTITY_NAME, Parameter_.CODE, normalizedCode);
        }

        validateTypeValueCompatibility(dto.type(), dto.value());

        Parameter entity = new Parameter();
        entity.setCode(normalizedCode);
        entity.setDescription(dto.description());
        entity.setValue(dto.value());
        entity.setType(dto.type());
        entity.setEditable(dto.editable() == null || dto.editable());

        Parameter saved = parameterRepository.save(entity);
        return toDTO(saved);
    }

    /**
     * Finds a parameter by its unique code. The result is cached (see {@link CacheConfig#PARAMETERS});
     * create, update and delete evict the affected codes (by key: eviction by key is immediate on
     * every provider, while clearing a whole Redis cache is deferred).
     *
     * @param code the parameter code
     * @return the parameter DTO
     * @throws EntityNotFoundException if no parameter with the given code exists
     */
    @Cacheable(cacheNames = CacheConfig.PARAMETERS, key = "#code")
    @Transactional(readOnly = true)
    public ParameterDTO findByCode(String code) {
        Parameter entity = parameterRepository.findByCode(code)
                .orElseThrow(() -> new EntityNotFoundException(ENTITY_NAME, code));
        return toDTO(entity);
    }

    /**
     * Updates an existing parameter identified by code.
     * <p>
     * Validates that the new value is compatible with the (potentially new) type.
     * Updates description, value, and type fields.
     *
     * @param code the parameter code identifying the entity
     * @param dto  the updated parameter data
     * @return the updated parameter
     * @throws EntityNotFoundException if no parameter with the given code exists
     * @throws ValidationException     if the parameter is not editable or the value is incompatible with the type
     */
    @Auditable(operationType = OperationType.UPDATE, section = AuditSection.SYSTEM, entityName = "Parameter")
    @Caching(evict = {
            @CacheEvict(cacheNames = CacheConfig.PARAMETERS, key = "#code"),
            @CacheEvict(cacheNames = CacheConfig.PARAMETERS, key = "#dto.code()?.trim()",
                    condition = "#dto.code() != null")
    })
    public ParameterDTO update(String code, ParameterDTO dto) {
        Parameter entity = parameterRepository.findByCode(code)
                .orElseThrow(() -> new EntityNotFoundException(ENTITY_NAME, code));

        if (!entity.isEditable()) {
            throw new ValidationException("Parameter '" + code + "' is not editable");
        }
        String normalizedCode = normalizeCode(dto.code());
        if (!entity.getCode().equals(normalizedCode) && parameterRepository.existsByCode(normalizedCode)) {
            throw new DuplicateEntityException(ENTITY_NAME, Parameter_.CODE, normalizedCode);
        }

        validateTypeValueCompatibility(dto.type(), dto.value());

        entity.setCode(normalizedCode);
        entity.setDescription(dto.description());
        entity.setValue(dto.value());
        entity.setType(dto.type());
        entity.setEditable(dto.editable() == null || dto.editable());

        Parameter saved = parameterRepository.save(entity);
        return toDTO(saved);
    }

    /**
     * Deletes a parameter by its code.
     *
     * @param code the parameter code
     * @throws EntityNotFoundException if no parameter with the given code exists
     * @throws ValidationException     if the parameter is not editable
     */
    @Auditable(operationType = OperationType.DELETE, section = AuditSection.SYSTEM, entityName = "Parameter")
    @CacheEvict(cacheNames = CacheConfig.PARAMETERS, key = "#code")
    public void delete(String code) {
        Parameter entity = parameterRepository.findByCode(code)
                .orElseThrow(() -> new EntityNotFoundException(ENTITY_NAME, code));
        if (!entity.isEditable()) {
            throw new ValidationException("Parameter '" + code + "' is not editable and cannot be deleted");
        }
        parameterRepository.delete(entity);
    }

    /**
     * Validates that the given value is compatible with the declared parameter type.
     * <ul>
     *   <li>INTEGER: value must be parseable as an integer ({@link Integer#parseInt})</li>
     *   <li>BOOLEAN: value must be exactly "true" or "false"</li>
     *   <li>DATE: value must be a valid ISO 8601 date or datetime</li>
     *   <li>STRING: any value is valid</li>
     * </ul>
     *
     * @param type  the declared parameter type
     * @param value the value to validate
     * @throws ValidationException if the value is incompatible with the type
     */
    void validateTypeValueCompatibility(ParameterType type, String value) {
        if (type == null || value == null) {
            return;
        }

        switch (type) {
            case INTEGER -> validateIntegerValue(value);
            case BOOLEAN -> validateBooleanValue(value);
            case DATE -> validateDateValue(value);
            case STRING -> {
                // Any value is valid for STRING type
            }
        }
    }

    private static void validateIntegerValue(String value) {
        try {
            Integer.parseInt(value);
        } catch (NumberFormatException e) {
            throw new ValidationException(
                    "Value '" + value + "' is not a valid integer for type INTEGER");
        }
    }

    private static void validateBooleanValue(String value) {
        if (!"true".equals(value) && !"false".equals(value)) {
            throw new ValidationException(
                    "Value '" + value + "' is not valid for type BOOLEAN. Must be 'true' or 'false'");
        }
    }

    private void validateDateValue(String value) {
        if (!isValidIso8601Date(value)) {
            throw new ValidationException(
                    "Value '" + value + "' is not a valid ISO 8601 date for type DATE");
        }
    }

    private String normalizeCode(String code) {
        return code == null ? null : code.trim();
    }

    private boolean isValidIso8601Date(String value) {
        // Try parsing as ISO 8601 date-time (e.g., 2024-01-15T10:30:00Z)
        try {
            OffsetDateTime.parse(value, DateTimeFormatter.ISO_OFFSET_DATE_TIME);
            return true;
        } catch (DateTimeParseException ignored) {
            // Fall through to try other formats
        }

        // Try parsing as ISO 8601 local date-time (e.g., 2024-01-15T10:30:00)
        try {
            java.time.LocalDateTime.parse(value, DateTimeFormatter.ISO_LOCAL_DATE_TIME);
            return true;
        } catch (DateTimeParseException ignored) {
            // Fall through to try date only
        }

        // Try parsing as ISO 8601 date (e.g., 2024-01-15)
        try {
            LocalDate.parse(value, DateTimeFormatter.ISO_LOCAL_DATE);
            return true;
        } catch (DateTimeParseException ignored) {
            return false;
        }
    }

    @Override
    protected Specification<Parameter> buildSpecification(ParameterCriteria criteria) {
        Specification<Parameter> spec = (root, query, cb) -> cb.conjunction();

        if (criteria.getCode() != null && !criteria.getCode().isBlank()) {
            spec = spec.and((root, query, cb) ->
                    LikePatterns.containsIgnoreCase(cb, root.get(Parameter_.CODE), criteria.getCode()));
        }

        if (criteria.getDescription() != null && !criteria.getDescription().isBlank()) {
            spec = spec.and((root, query, cb) ->
                    LikePatterns.containsIgnoreCase(cb, root.get(Parameter_.DESCRIPTION), criteria.getDescription()));
        }

        if (criteria.getType() != null) {
            spec = spec.and((root, query, cb) ->
                    cb.equal(root.get(Parameter_.TYPE), criteria.getType()));
        }

        return spec;
    }

    @Override
    protected List<CsvColumn<ParameterDTO>> csvColumns() {
        return List.of(
                CsvColumn.of("parameters.code", ParameterDTO::code),
                CsvColumn.of("parameters.description", ParameterDTO::description),
                CsvColumn.of("parameters.value", ParameterDTO::value),
                CsvColumn.of("parameters.type", ParameterDTO::type));
    }

    @Override
    protected ParameterDTO toDTO(Parameter entity) {
        return new ParameterDTO(
                entity.getId(),
                entity.getCode(),
                entity.getDescription(),
                entity.getValue(),
                entity.getType(),
                entity.isEditable(),
                entity.getCreatedAt(),
                entity.getLastModifiedAt()
        );
    }
}
