package org.myorganization.template.webapp.controller;

import java.util.Set;

import org.myorganization.template.webapp.security.AuthenticatedUser;
import org.myorganization.template.core.helper.csv.CsvContext;
import org.myorganization.template.core.helper.SortWhitelist;
import org.myorganization.template.core.service.ActionService;
import org.myorganization.template.domain.criteria.ActionCriteria;
import org.myorganization.template.domain.dto.ActionDTO;
import org.myorganization.template.domain.entity.Action_;
import org.myorganization.template.domain.entity.BaseEntity_;
import org.myorganization.template.domain.enums.ActionType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

/**
 * REST controller implementation for action (permission) management.
 * <p>
 * Actions are seeded via Liquibase and cannot be created or deleted via the API.
 * Only updates to name, description and type are permitted.
 * POST and DELETE operations delegate to {@link ActionService} which throws
 * {@link org.myorganization.template.domain.exception.MethodNotAllowedException}.
 */
@RestController
@RequiredArgsConstructor
public class ActionControllerImpl implements ActionController {

    /** Fields on {@code Action} that clients may use to sort the listing (SEC-10). */
    private static final Set<String> ALLOWED_SORT_FIELDS =
            Set.of(BaseEntity_.ID, Action_.CODE, Action_.NAME, Action_.TYPE, Action_.DESCRIPTION,
                    BaseEntity_.CREATED_AT, BaseEntity_.LAST_MODIFIED_AT);

    private final ActionService actionService;

    @Override
    public ResponseEntity<Page<ActionDTO>> findBy(
            String code,
            String name,
            ActionType type,
            Pageable pageable) {

        ActionCriteria criteria = new ActionCriteria(code, name, type);
        criteria.setLoggedUsername(AuthenticatedUser.username());

        criteria.setPageable(SortWhitelist.restrict(pageable, ALLOWED_SORT_FIELDS));
        Page<ActionDTO> result = actionService.findByCriteria(criteria);
        return ResponseEntity.ok(result);
    }

    @Override
    public ResponseEntity<Long> countBy(
            String code,
            String name,
            ActionType type) {

        ActionCriteria criteria = new ActionCriteria(code, name, type);
        criteria.setLoggedUsername(AuthenticatedUser.username());
        long total = actionService.countByCriteria(criteria);
        return ResponseEntity.ok(total);
    }

    @Override
    public ResponseEntity<ActionDTO> findById(Long id) {
        ActionDTO action = actionService.findById(id);
        return ResponseEntity.ok(action);
    }

    @Override
    public ResponseEntity<ActionDTO> update(Long id, ActionDTO dto) {
        ActionDTO updated = actionService.update(id, dto);
        return ResponseEntity.ok(updated);
    }

    @Override
    public ResponseEntity<ActionDTO> create(ActionDTO dto) {
        // Delegates to ActionService which throws MethodNotAllowedException
        ActionDTO created = actionService.create(dto);
        return ResponseEntity.ok(created);
    }

    @Override
    public ResponseEntity<Void> delete(Long id) {
        // Delegates to ActionService which throws MethodNotAllowedException
        actionService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @Override
    public ResponseEntity<byte[]> export(
            String code,
            String name,
            ActionType type,
            Pageable pageable,
            CsvContext ctx) {
        ActionCriteria criteria = new ActionCriteria(code, name, type);
        criteria.setLoggedUsername(AuthenticatedUser.username());
        criteria.setPageable(SortWhitelist.restrict(pageable, ALLOWED_SORT_FIELDS));
        return CsvResponse.of(actionService.exportCsv(criteria, ctx), "actions");
    }
}
