package org.myorganization.template.core.repository;

import java.util.Optional;

import org.myorganization.template.domain.entity.SqlHistory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Repository for SQL editor history entries.
 */
public interface SqlHistoryRepository extends JpaRepository<SqlHistory, Long> {

    /**
     * Finds the history entries of a user.
     *
     * @param username the owner username
     * @param pageable pagination and sorting
     * @return a page of entries owned by the user
     */
    Page<SqlHistory> findByUsername(String username, Pageable pageable);

    /**
     * Finds an entry by id restricted to its owner.
     *
     * @param id       the entry id
     * @param username the owner username
     * @return the entry when it exists and belongs to the user
     */
    Optional<SqlHistory> findByIdAndUsername(Long id, String username);
}
