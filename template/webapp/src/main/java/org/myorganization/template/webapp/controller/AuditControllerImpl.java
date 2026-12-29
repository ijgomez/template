package org.myorganization.template.webapp.controller;

import java.time.OffsetDateTime;
import java.util.Set;

import org.myorganization.template.webapp.security.AuthenticatedUser;
import org.myorganization.template.core.helper.csv.CsvContext;
import org.myorganization.template.core.helper.SortWhitelist;
import org.myorganization.template.core.service.AuditService;
import org.myorganization.template.domain.criteria.AuditCriteria;
import org.myorganization.template.domain.dto.AuditLogDTO;
import org.myorganization.template.domain.entity.AuditLog_;
import org.myorganization.template.domain.enums.AuditSection;
import org.myorganization.template.domain.enums.OperationType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

/**
 * REST controller implementation of {@link AuditController}.
 */
@RestController
@RequiredArgsConstructor
public class AuditControllerImpl implements AuditController {

    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of(
            AuditLog_.ID, AuditLog_.TIMESTAMP, AuditLog_.USERNAME, AuditLog_.OPERATION_TYPE,
            AuditLog_.SECTION, AuditLog_.ENTITY_ID, AuditLog_.ENTITY_NAME);

    private final AuditService auditService;

    @Override
    public ResponseEntity<Page<AuditLogDTO>> findBy(
            OffsetDateTime fromDate,
            OffsetDateTime toDate,
            String username,
            OperationType operationType,
            AuditSection section,
            Pageable pageable) {

        AuditCriteria criteria = new AuditCriteria(fromDate, toDate, username, operationType, section);
        criteria.setLoggedUsername(AuthenticatedUser.username());

        criteria.setPageable(SortWhitelist.restrict(pageable, ALLOWED_SORT_FIELDS));
        Page<AuditLogDTO> page = auditService.findByCriteria(criteria);
        return ResponseEntity.ok(page);
    }

    @Override
    public ResponseEntity<Long> countBy(
            OffsetDateTime fromDate,
            OffsetDateTime toDate,
            String username,
            OperationType operationType,
            AuditSection section) {

        AuditCriteria criteria = new AuditCriteria(fromDate, toDate, username, operationType, section);
        criteria.setLoggedUsername(AuthenticatedUser.username());
        long total = auditService.countByCriteria(criteria);
        return ResponseEntity.ok(total);
    }

    @Override
    public ResponseEntity<byte[]> export(
            OffsetDateTime fromDate,
            OffsetDateTime toDate,
            String username,
            OperationType operationType,
            AuditSection section,
            Pageable pageable,
            CsvContext ctx) {
        AuditCriteria criteria = new AuditCriteria(fromDate, toDate, username, operationType, section);
        criteria.setLoggedUsername(AuthenticatedUser.username());
        criteria.setPageable(SortWhitelist.restrict(pageable, ALLOWED_SORT_FIELDS));
        return CsvResponse.of(auditService.exportCsv(criteria, ctx), "audit");
    }
}
