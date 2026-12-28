package org.myorganization.template.webapp.controller;

import org.myorganization.template.domain.dto.SqlExecutionRequest;
import org.myorganization.template.domain.dto.SqlExecutionResponseDTO;
import org.myorganization.template.domain.dto.SqlHistoryDTO;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;

import jakarta.validation.Valid;

/**
 * REST controller for the administration SQL editor.
 * <p>
 * Access requires the {@code SQL_EDITOR_EXECUTE} authority. Every operation is bound to the
 * authenticated user.
 */
@RequestMapping("/api/v1/administration/sql-editor")
public interface SqlEditorController {

    /**
     * Executes a SQL script as the authenticated user.
     *
     * @param request the script to execute
     * @return 200 OK with the result of each statement
     */
    @PostMapping("/execute")
    ResponseEntity<SqlExecutionResponseDTO> execute(@Valid @RequestBody SqlExecutionRequest request);

    /**
     * Lists the authenticated user's execution history. Allowed sort properties are
     * {@code createdAt}, {@code status} and {@code durationMs}; the default is {@code createdAt,desc}.
     *
     * @param pageable pagination information (page, size, sort)
     * @return 200 OK with a page of history entries
     */
    @GetMapping("/history")
    ResponseEntity<Page<SqlHistoryDTO>> findHistory(Pageable pageable);

    /**
     * Deletes a history entry owned by the authenticated user.
     *
     * @param id the entry id
     * @return 204 No Content; 404 if the entry does not exist or belongs to another user
     */
    @DeleteMapping("/history/{id}")
    ResponseEntity<Void> deleteHistory(@PathVariable Long id);
}
