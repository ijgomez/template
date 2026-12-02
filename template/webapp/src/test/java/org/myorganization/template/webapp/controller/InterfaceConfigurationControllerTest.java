package org.myorganization.template.webapp.controller;

import java.time.OffsetDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.myorganization.template.core.service.InterfaceConfigurationService;
import org.myorganization.template.domain.criteria.InterfaceCriteria;
import org.myorganization.template.domain.dto.InterfaceDTO;
import org.myorganization.template.domain.enums.InterfaceStatus;
import org.myorganization.template.domain.exception.EntityNotFoundException;
import org.myorganization.template.domain.exception.ValidationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link InterfaceConfigurationControllerImpl}.
 */
class InterfaceConfigurationControllerTest {

    private InterfaceConfigurationService interfaceConfigurationService;
    private InterfaceConfigurationControllerImpl controller;

    @BeforeEach
    void setUp() {
        interfaceConfigurationService = mock(InterfaceConfigurationService.class);
        controller = new InterfaceConfigurationControllerImpl(interfaceConfigurationService);
    }

    @Test
    void findByCriteria_shouldReturnPageOfInterfaces() {
        Pageable pageable = PageRequest.of(0, 5);
        Page<InterfaceDTO> page = new PageImpl<>(List.of(sampleInterface(1L, "REST API")), pageable, 1);
        when(interfaceConfigurationService.findByCriteria(argThat((InterfaceCriteria c) -> pageable.equals(c.getPageable())))).thenReturn(page);

        ResponseEntity<Page<InterfaceDTO>> response =
                controller.findBy("rest", null, InterfaceStatus.ACTIVE, pageable);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getContent()).hasSize(1);
        InterfaceCriteria expected = new InterfaceCriteria("rest", null, InterfaceStatus.ACTIVE);
        expected.setPageable(pageable);
        verify(interfaceConfigurationService).findByCriteria(eq(expected));
    }

    @Test
    void findByCriteria_withInvalidSort_shouldThrowValidationException() {
        assertThatThrownBy(() -> controller.findBy(null, null, null,
                PageRequest.of(0, 5, Sort.by("campoInexistente"))))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("campoInexistente");
        verify(interfaceConfigurationService, never()).findByCriteria(any(InterfaceCriteria.class));
    }

    @Test
    void findByCriteria_withValidSort_shouldPassSortedPageableToService() {
        Page<InterfaceDTO> page = new PageImpl<>(List.of(), PageRequest.of(0, 5), 0);
        when(interfaceConfigurationService.findByCriteria(any(InterfaceCriteria.class))).thenReturn(page);

        controller.findBy(null, null, null,
                PageRequest.of(0, 5, Sort.by(Sort.Direction.DESC, "checkFrequency")));

        ArgumentCaptor<InterfaceCriteria> captor = ArgumentCaptor.forClass(InterfaceCriteria.class);
        verify(interfaceConfigurationService).findByCriteria(captor.capture());
        Sort.Order order = captor.getValue().getPageable().getSort().getOrderFor("checkFrequency");
        assertThat(order).isNotNull();
        assertThat(order.getDirection()).isEqualTo(Sort.Direction.DESC);
    }

    @Test
    void findById_shouldReturnInterface() {
        InterfaceDTO dto = sampleInterface(1L, "REST API");
        when(interfaceConfigurationService.findById(1L)).thenReturn(dto);

        ResponseEntity<InterfaceDTO> response = controller.findById(1L);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().id()).isEqualTo(1L);
        assertThat(response.getBody().name()).isEqualTo("REST API");
    }

    @Test
    void findById_notFound_shouldThrowEntityNotFoundException() {
        when(interfaceConfigurationService.findById(99L)).thenThrow(new EntityNotFoundException("Interface", 99L));

        assertThatThrownBy(() -> controller.findById(99L))
                .isInstanceOf(EntityNotFoundException.class);
    }

    private InterfaceDTO sampleInterface(Long id, String name) {
        return new InterfaceDTO(id, name, "Description for " + name,
                "https://example.com/api", "REST", InterfaceStatus.ACTIVE, 60,
                OffsetDateTime.now(), OffsetDateTime.now());
    }

}
