package org.myorganization.template.core.service;

import java.util.Set;

import org.myorganization.template.core.helper.SortWhitelist;
import org.myorganization.template.core.repository.SqlHistoryRepository;
import org.myorganization.template.domain.dto.SqlHistoryDTO;
import org.myorganization.template.domain.entity.BaseEntity_;
import org.myorganization.template.domain.entity.SqlHistory;
import org.myorganization.template.domain.enums.SqlExecutionStatus;
import org.myorganization.template.domain.exception.EntityNotFoundException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Manages the per-user history of the SQL editor.
 * <p>
 * Entries are written in their own transaction so they survive the rollback of the
 * script execution transaction.
 */
@Service
public class SqlEditorHistoryService {

    private static final Set<String> SORTABLE = Set.of("createdAt", "status", "durationMs");

    private final SqlHistoryRepository sqlHistoryRepository;

    public SqlEditorHistoryService(SqlHistoryRepository sqlHistoryRepository) {
        this.sqlHistoryRepository = sqlHistoryRepository;
    }

    /**
     * Persists a history entry in a new transaction.
     *
     * @param username   the user who executed the script
     * @param sqlText    the full text received
     * @param status     the execution status
     * @param durationMs the duration in milliseconds
     * @return the persisted entry
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public SqlHistoryDTO save(String username, String sqlText, SqlExecutionStatus status, long durationMs) {
        SqlHistory entry = new SqlHistory();
        entry.setUsername(username);
        entry.setSqlText(sqlText);
        entry.setStatus(status);
        entry.setDurationMs(durationMs);
        return toDTO(sqlHistoryRepository.save(entry));
    }

    /**
     * Lists the entries of a user, newest first unless another allowed sort is requested.
     *
     * @param username the owner username
     * @param pageable pagination and sorting (allowed: createdAt, status, durationMs)
     * @return a page of the user's entries
     */
    @Transactional(readOnly = true)
    public Page<SqlHistoryDTO> findByUser(String username, Pageable pageable) {
        Pageable restricted = SortWhitelist.restrict(pageable, SORTABLE);
        if (restricted.isUnpaged()) {
            restricted = PageRequest.of(0, Integer.MAX_VALUE, Sort.by(Sort.Direction.DESC, BaseEntity_.CREATED_AT));
        } else if (restricted.getSort().isUnsorted()) {
            restricted = PageRequest.of(restricted.getPageNumber(), restricted.getPageSize(),
                    Sort.by(Sort.Direction.DESC, BaseEntity_.CREATED_AT));
        }
        return sqlHistoryRepository.findByUsername(username, restricted).map(SqlEditorHistoryService::toDTO);
    }

    /**
     * Deletes an entry owned by the user.
     *
     * @param id       the entry id
     * @param username the requesting username
     * @throws EntityNotFoundException if the entry does not exist or belongs to another user
     */
    @Transactional
    public void deleteOwn(Long id, String username) {
        SqlHistory entry = sqlHistoryRepository.findByIdAndUsername(id, username)
                .orElseThrow(() -> new EntityNotFoundException("SqlHistory", id));
        sqlHistoryRepository.delete(entry);
    }

    private static SqlHistoryDTO toDTO(SqlHistory entity) {
        return new SqlHistoryDTO(entity.getId(), entity.getSqlText(), entity.getStatus(),
                entity.getDurationMs(), entity.getCreatedAt());
    }
}
