package org.myorganization.template.webapp.controller;

import java.util.Set;

import org.myorganization.template.webapp.security.AuthenticatedUser;
import org.myorganization.template.core.helper.csv.CsvContext;
import org.myorganization.template.core.helper.SortWhitelist;
import org.myorganization.template.core.service.ParameterService;
import org.myorganization.template.domain.criteria.ParameterCriteria;
import org.myorganization.template.domain.dto.ParameterDTO;
import org.myorganization.template.domain.entity.BaseEntity_;
import org.myorganization.template.domain.entity.Parameter_;
import org.myorganization.template.domain.enums.ParameterType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

/**
 * REST controller implementation of {@link ParameterController}.
 */
@RestController
@RequiredArgsConstructor
public class ParameterControllerImpl implements ParameterController {

    private static final Set<String> ALLOWED_SORT_FIELDS =
            Set.of(BaseEntity_.ID, Parameter_.CODE, Parameter_.DESCRIPTION, Parameter_.TYPE,
                    BaseEntity_.CREATED_AT, BaseEntity_.LAST_MODIFIED_AT);

    private final ParameterService parameterService;

    @Override
    public ResponseEntity<Page<ParameterDTO>> findBy(
            String code,
            String description,
            ParameterType type,
            Pageable pageable) {

        ParameterCriteria criteria = new ParameterCriteria(code, description, type);
        criteria.setLoggedUsername(AuthenticatedUser.username());

        criteria.setPageable(SortWhitelist.restrict(pageable, ALLOWED_SORT_FIELDS));
        Page<ParameterDTO> page = parameterService.findByCriteria(criteria);
        return ResponseEntity.ok(page);
    }

    @Override
    public ResponseEntity<Long> countBy(
            String code,
            String description,
            ParameterType type) {

        ParameterCriteria criteria = new ParameterCriteria(code, description, type);
        criteria.setLoggedUsername(AuthenticatedUser.username());
        long total = parameterService.countByCriteria(criteria);
        return ResponseEntity.ok(total);
    }

    @Override
    public ResponseEntity<ParameterDTO> create(ParameterDTO dto) {
        ParameterDTO created = parameterService.create(dto);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @Override
    public ResponseEntity<ParameterDTO> findByCode(String code) {
        ParameterDTO dto = parameterService.findByCode(code);
        return ResponseEntity.ok(dto);
    }

    @Override
    public ResponseEntity<ParameterDTO> update(String code, ParameterDTO dto) {
        ParameterDTO updated = parameterService.update(code, dto);
        return ResponseEntity.ok(updated);
    }

    @Override
    public ResponseEntity<Void> delete(String code) {
        parameterService.delete(code);
        return ResponseEntity.noContent().build();
    }

    @Override
    public ResponseEntity<byte[]> export(
            String code,
            String description,
            ParameterType type,
            Pageable pageable,
            CsvContext ctx) {
        ParameterCriteria criteria = new ParameterCriteria(code, description, type);
        criteria.setLoggedUsername(AuthenticatedUser.username());
        criteria.setPageable(SortWhitelist.restrict(pageable, ALLOWED_SORT_FIELDS));
        return CsvResponse.of(parameterService.exportCsv(criteria, ctx), "parameters");
    }
}
