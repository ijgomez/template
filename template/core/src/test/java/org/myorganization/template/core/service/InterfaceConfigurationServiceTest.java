package org.myorganization.template.core.service;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.myorganization.template.core.repository.InterfaceRepository;
import org.myorganization.template.domain.criteria.InterfaceCriteria;
import org.myorganization.template.domain.dto.InterfaceDTO;
import org.myorganization.template.domain.entity.Interface;
import org.myorganization.template.domain.enums.InterfaceStatus;
import org.myorganization.template.domain.exception.EntityNotFoundException;
import org.myorganization.template.domain.exception.MethodNotAllowedException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InterfaceConfigurationServiceTest {

    @Mock
    private InterfaceRepository interfaceRepository;

    private InterfaceConfigurationService interfaceConfigurationService;

    @BeforeEach
    void setUp() {
        interfaceConfigurationService = new InterfaceConfigurationService(interfaceRepository);
    }

    // ─── findByCriteria ──────────────────────────────────────────────────────────

    @Test
    @DisplayName("findByCriteria: maps the repository page to DTOs")
    @SuppressWarnings("unchecked")
    void findByCriteria_returnsMappedPage() {
        Pageable pageable = PageRequest.of(0, 5);
        Interface iface = createInterface(1L, "REST API", "desc", "https://api.example.com",
                "REST", InterfaceStatus.ACTIVE, 60);
        when(interfaceRepository.findAll(any(Specification.class), eq(pageable)))
                .thenReturn(new PageImpl<>(List.of(iface), pageable, 1));

        InterfaceCriteria criteria = new InterfaceCriteria("rest", null, InterfaceStatus.ACTIVE);
        criteria.setPageable(pageable);
        Page<InterfaceDTO> result = interfaceConfigurationService.findByCriteria(criteria);

        assertThat(result.getTotalElements()).isEqualTo(1);
        assertThat(result.getContent().get(0).name()).isEqualTo("REST API");
        verify(interfaceRepository).findAll(any(Specification.class), eq(pageable));
    }

    @Test
    @DisplayName("findByCriteria: empty criteria still queries with a specification")
    @SuppressWarnings("unchecked")
    void findByCriteria_emptyCriteria() {
        Pageable pageable = PageRequest.of(0, 5);
        when(interfaceRepository.findAll(any(Specification.class), eq(pageable)))
                .thenReturn(new PageImpl<>(List.of(), pageable, 0));

        InterfaceCriteria criteria = new InterfaceCriteria(null, null, null);
        criteria.setPageable(pageable);
        Page<InterfaceDTO> result = interfaceConfigurationService.findByCriteria(criteria);

        assertThat(result.getContent()).isEmpty();
    }

    // ─── findById ────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("findById: existing interface returns InterfaceDTO")
    void findById_existingInterface_returnsDTO() {
        Interface iface = createInterface(1L, "REST API", "External REST API", "https://api.example.com",
                "REST", InterfaceStatus.ACTIVE, 60);

        when(interfaceRepository.findById(1L)).thenReturn(Optional.of(iface));

        InterfaceDTO result = interfaceConfigurationService.findById(1L);

        assertThat(result.id()).isEqualTo(1L);
        assertThat(result.name()).isEqualTo("REST API");
        assertThat(result.description()).isEqualTo("External REST API");
        assertThat(result.url()).isEqualTo("https://api.example.com");
        assertThat(result.protocol()).isEqualTo("REST");
        assertThat(result.status()).isEqualTo(InterfaceStatus.ACTIVE);
        assertThat(result.checkFrequency()).isEqualTo(60);
    }

    @Test
    @DisplayName("findById: non-existing interface throws EntityNotFoundException")
    void findById_nonExistingInterface_throwsEntityNotFoundException() {
        when(interfaceRepository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> interfaceConfigurationService.findById(999L))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessageContaining("Interface")
                .hasMessageContaining("999");
    }

    // ─── CUD operations (405) ────────────────────────────────────────────────────

    @Test
    @DisplayName("create: always throws MethodNotAllowedException")
    void create_throwsMethodNotAllowedException() {
        InterfaceDTO dto = new InterfaceDTO(null, "New", "desc", "url", "REST",
                InterfaceStatus.ACTIVE, 30, null, null);

        assertThatThrownBy(() -> interfaceConfigurationService.create(dto))
                .isInstanceOf(MethodNotAllowedException.class)
                .hasMessageContaining("creation is not allowed");

        verify(interfaceRepository, never()).save(any());
    }

    @Test
    @DisplayName("update: always throws MethodNotAllowedException")
    void update_throwsMethodNotAllowedException() {
        InterfaceDTO dto = new InterfaceDTO(1L, "Updated", "desc", "url", "REST",
                InterfaceStatus.ACTIVE, 30, null, null);

        assertThatThrownBy(() -> interfaceConfigurationService.update(1L, dto))
                .isInstanceOf(MethodNotAllowedException.class)
                .hasMessageContaining("update is not allowed");

        verify(interfaceRepository, never()).save(any());
    }

    @Test
    @DisplayName("delete: always throws MethodNotAllowedException")
    void delete_throwsMethodNotAllowedException() {
        assertThatThrownBy(() -> interfaceConfigurationService.delete(1L))
                .isInstanceOf(MethodNotAllowedException.class)
                .hasMessageContaining("deletion is not allowed");

        verify(interfaceRepository, never()).delete(any(Interface.class));
        verify(interfaceRepository, never()).deleteById(any());
    }

    // ─── Helpers ─────────────────────────────────────────────────────────────────

    private Interface createInterface(Long id, String name, String description, String url,
                                      String protocol, InterfaceStatus status, Integer checkFrequency) {
        Interface iface = new Interface();
        iface.setId(id);
        iface.setName(name);
        iface.setDescription(description);
        iface.setUrl(url);
        iface.setProtocol(protocol);
        iface.setStatus(status);
        iface.setCheckFrequency(checkFrequency);
        iface.setCreatedAt(OffsetDateTime.now(ZoneOffset.UTC));
        iface.setLastModifiedAt(OffsetDateTime.now(ZoneOffset.UTC));
        return iface;
    }
}
