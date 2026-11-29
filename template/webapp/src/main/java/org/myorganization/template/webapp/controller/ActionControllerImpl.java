package org.myorganization.template.webapp.controller;

import java.util.Set;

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
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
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
@RequestMapping("/api/v1/administration/security/actions")
@RequiredArgsConstructor
public class ActionControllerImpl implements ActionController {

    /** Fields on {@code Action} that clients may use to sort the listing (SEC-10). */
    private static final Set<String> ALLOWED_SORT_FIELDS =
            Set.of(BaseEntity_.ID, Action_.CODE, Action_.NAME, Action_.TYPE, Action_.DESCRIPTION,
                    BaseEntity_.CREATED_AT, BaseEntity_.LAST_MODIFIED_AT);

    private final ActionService actionService;

    @Override
    @GetMapping
    public ResponseEntity<Page<ActionDTO>> findAll(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String code,
            @RequestParam(required = false) String name,
            @RequestParam(required = false) ActionType type,
            @RequestParam(required = false) String sort) {

        ActionCriteria criteria = new ActionCriteria(code, name, type);
        Pageable pageable = SortWhitelist.buildPageable(page, size, sort, ALLOWED_SORT_FIELDS);
        Page<ActionDTO> result = actionService.findByCriteria(criteria, pageable);
        return ResponseEntity.ok(result);
    }

    @Override
    @GetMapping("/count")
    public ResponseEntity<Long> count(
            @RequestParam(required = false) String code,
            @RequestParam(required = false) String name,
            @RequestParam(required = false) ActionType type) {

        ActionCriteria criteria = new ActionCriteria(code, name, type);
        long total = actionService.countByCriteria(criteria);
        return ResponseEntity.ok(total);
    }

    @Override
    @GetMapping("/{id}")
    public ResponseEntity<ActionDTO> findById(@PathVariable Long id) {
        ActionDTO action = actionService.findById(id);
        return ResponseEntity.ok(action);
    }

    @Override
    @PutMapping("/{id}")
    public ResponseEntity<ActionDTO> update(@PathVariable Long id, @Valid @RequestBody ActionDTO dto) {
        ActionDTO updated = actionService.update(id, dto);
        return ResponseEntity.ok(updated);
    }

    @Override
    @PostMapping
    public ResponseEntity<ActionDTO> create(@RequestBody ActionDTO dto) {
        // Delegates to ActionService which throws MethodNotAllowedException
        ActionDTO created = actionService.create(dto);
        return ResponseEntity.ok(created);
    }

    @Override
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        // Delegates to ActionService which throws MethodNotAllowedException
        actionService.delete(id);
        return ResponseEntity.noContent().build();
    }

}
