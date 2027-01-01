package org.myorganization.template.webapp.controller;

import java.util.Set;

import org.myorganization.template.core.helper.SortWhitelist;
import org.myorganization.template.core.service.SqlEditorHistoryService;
import org.myorganization.template.core.service.SqlEditorService;
import org.myorganization.template.domain.dto.SqlExecutionRequest;
import org.myorganization.template.domain.dto.SqlExecutionResponseDTO;
import org.myorganization.template.domain.dto.SqlHistoryDTO;
import org.myorganization.template.domain.entity.BaseEntity_;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

/**
 * REST controller implementation of {@link SqlEditorController}. Delegates to the core services.
 */
@RestController
@RequiredArgsConstructor
public class SqlEditorControllerImpl implements SqlEditorController {

    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of("createdAt", "status", "durationMs");

    private final SqlEditorService sqlEditorService;
    private final SqlEditorHistoryService sqlEditorHistoryService;

    @Override
    public ResponseEntity<SqlExecutionResponseDTO> execute(SqlExecutionRequest request) {
        return ResponseEntity.ok(sqlEditorService.execute(request.sql(), getAuthenticatedUsername()));
    }

    @Override
    public ResponseEntity<Page<SqlHistoryDTO>> findHistory(Pageable pageable) {
        Pageable restricted = SortWhitelist.restrict(pageable, ALLOWED_SORT_FIELDS);
        if (restricted.isPaged() && restricted.getSort().isUnsorted()) {
            restricted = PageRequest.of(restricted.getPageNumber(), restricted.getPageSize(),
                    Sort.by(Sort.Direction.DESC, BaseEntity_.CREATED_AT));
        }
        return ResponseEntity.ok(sqlEditorHistoryService.findByUser(getAuthenticatedUsername(), restricted));
    }

    @Override
    public ResponseEntity<Void> deleteHistory(Long id) {
        sqlEditorHistoryService.deleteOwn(id, getAuthenticatedUsername());
        return ResponseEntity.noContent().build();
    }

    private String getAuthenticatedUsername() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            throw new AuthenticationCredentialsNotFoundException("No authenticated user in security context");
        }
        return authentication.getName();
    }
}
