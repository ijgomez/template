package org.myorganization.template.core.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.myorganization.template.core.repository.SqlHistoryRepository;
import org.myorganization.template.domain.dto.SqlHistoryDTO;
import org.myorganization.template.domain.entity.SqlHistory;
import org.myorganization.template.domain.enums.SqlExecutionStatus;
import org.myorganization.template.domain.exception.EntityNotFoundException;
import org.myorganization.template.domain.exception.ValidationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

@ExtendWith(MockitoExtension.class)
class SqlEditorHistoryServiceTest {

    @Mock
    private SqlHistoryRepository repository;

    private SqlEditorHistoryService service;

    @BeforeEach
    void setUp() {
        service = new SqlEditorHistoryService(repository);
    }

    @Test
    @DisplayName("save persists user, text, status and duration and returns the DTO")
    void savePersistsEntry() {
        when(repository.save(any(SqlHistory.class))).thenAnswer(inv -> {
            SqlHistory h = inv.getArgument(0);
            h.setId(3L);
            return h;
        });

        SqlHistoryDTO dto = service.save("admin", "SELECT 1", SqlExecutionStatus.SUCCESS, 12L);

        ArgumentCaptor<SqlHistory> captor = ArgumentCaptor.forClass(SqlHistory.class);
        verify(repository).save(captor.capture());
        SqlHistory saved = captor.getValue();
        assertThat(saved.getUsername()).isEqualTo("admin");
        assertThat(saved.getSqlText()).isEqualTo("SELECT 1");
        assertThat(saved.getStatus()).isEqualTo(SqlExecutionStatus.SUCCESS);
        assertThat(saved.getDurationMs()).isEqualTo(12L);
        assertThat(dto.id()).isEqualTo(3L);
        assertThat(dto.sqlText()).isEqualTo("SELECT 1");
        assertThat(dto.status()).isEqualTo(SqlExecutionStatus.SUCCESS);
        assertThat(dto.durationMs()).isEqualTo(12L);
    }

    @Test
    @DisplayName("findByUser defaults to createdAt descending when no sort is given")
    void findByUserDefaultsToNewestFirst() {
        when(repository.findByUsername(anyString(), any(Pageable.class))).thenReturn(new PageImpl<>(List.of()));

        service.findByUser("admin", PageRequest.of(0, 10));

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(repository).findByUsername(org.mockito.ArgumentMatchers.eq("admin"), captor.capture());
        assertThat(captor.getValue().getSort().getOrderFor("createdAt").getDirection())
                .isEqualTo(Sort.Direction.DESC);
        assertThat(captor.getValue().getPageSize()).isEqualTo(10);
    }

    @Test
    @DisplayName("findByUser keeps an allowed sort and maps entities to DTOs")
    void findByUserKeepsAllowedSort() {
        SqlHistory h = new SqlHistory();
        h.setId(1L);
        h.setUsername("admin");
        h.setSqlText("SELECT 1");
        h.setStatus(SqlExecutionStatus.FAILED);
        h.setDurationMs(4L);
        when(repository.findByUsername(anyString(), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(h)));

        Page<SqlHistoryDTO> page = service.findByUser("admin",
                PageRequest.of(0, 5, Sort.by(Sort.Direction.ASC, "durationMs")));

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(repository).findByUsername(org.mockito.ArgumentMatchers.eq("admin"), captor.capture());
        assertThat(captor.getValue().getSort().getOrderFor("durationMs").getDirection())
                .isEqualTo(Sort.Direction.ASC);
        assertThat(page.getContent()).extracting(SqlHistoryDTO::status).containsExactly(SqlExecutionStatus.FAILED);
    }

    @Test
    @DisplayName("findByUser rejects a sort property that is not allowed")
    void findByUserRejectsDisallowedSort() {
        Pageable pageable = PageRequest.of(0, 5, Sort.by("username"));

        assertThatThrownBy(() -> service.findByUser("admin", pageable)).isInstanceOf(ValidationException.class);

        verifyNoInteractions(repository);
    }

    @Test
    @DisplayName("deleteOwn deletes the entry when it belongs to the user")
    void deleteOwnDeletesOwnEntry() {
        SqlHistory h = new SqlHistory();
        when(repository.findByIdAndUsername(1L, "admin")).thenReturn(Optional.of(h));

        service.deleteOwn(1L, "admin");

        verify(repository).delete(h);
    }

    @Test
    @DisplayName("deleteOwn on another user's entry throws EntityNotFoundException and deletes nothing")
    void deleteOwnOfOtherUserThrows() {
        when(repository.findByIdAndUsername(1L, "mallory")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.deleteOwn(1L, "mallory")).isInstanceOf(EntityNotFoundException.class);

        verify(repository, never()).delete(any(SqlHistory.class));
    }
}
