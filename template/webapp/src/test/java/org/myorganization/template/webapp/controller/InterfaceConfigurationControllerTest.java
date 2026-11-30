package org.myorganization.template.webapp.controller;

import java.time.OffsetDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.myorganization.template.core.service.InterfaceService;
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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link InterfaceConfigurationControllerImpl}.
 */
class InterfaceConfigurationControllerTest {

    private InterfaceService interfaceService;
    private InterfaceConfigurationControllerImpl controller;

    @BeforeEach
    void setUp() {
        interfaceService = mock(InterfaceService.class);
        controller = new InterfaceConfigurationControllerImpl(interfaceService);
    }

    @Test
    void findAll_shouldReturnListOfInterfaces() {
        InterfaceDTO dto1 = sampleInterface(1L, "REST API");
        InterfaceDTO dto2 = sampleInterface(2L, "SOAP Service");
        when(interfaceService.findAll()).thenReturn(List.of(dto1, dto2));

        ResponseEntity<List<InterfaceDTO>> response = controller.findAll();

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).hasSize(2);
        assertThat(response.getBody().get(0).name()).isEqualTo("REST API");
        assertThat(response.getBody().get(1).name()).isEqualTo("SOAP Service");
    }

    @Test
    void findByCriteria_shouldReturnPageOfInterfaces() {
        Pageable pageable = PageRequest.of(0, 5);
        Page<InterfaceDTO> page = new PageImpl<>(List.of(sampleInterface(1L, "REST API")), pageable, 1);
        when(interfaceService.findByCriteria(any(InterfaceCriteria.class), eq(pageable))).thenReturn(page);

        ResponseEntity<Page<InterfaceDTO>> response =
                controller.findByCriteria(0, 5, "rest", null, InterfaceStatus.ACTIVE, null);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getContent()).hasSize(1);
        verify(interfaceService).findByCriteria(
                eq(new InterfaceCriteria("rest", null, InterfaceStatus.ACTIVE)), eq(pageable));
    }

    @Test
    void findByCriteria_withInvalidSort_shouldThrowValidationException() {
        assertThatThrownBy(() -> controller.findByCriteria(0, 5, null, null, null, "campoInexistente,asc"))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("campoInexistente");
        verify(interfaceService, never()).findByCriteria(any(InterfaceCriteria.class), any(Pageable.class));
    }

    @Test
    void findByCriteria_withValidSort_shouldPassSortedPageableToService() {
        Page<InterfaceDTO> page = new PageImpl<>(List.of(), PageRequest.of(0, 5), 0);
        when(interfaceService.findByCriteria(any(InterfaceCriteria.class), any(Pageable.class))).thenReturn(page);

        controller.findByCriteria(0, 5, null, null, null, "checkFrequency,desc");

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(interfaceService).findByCriteria(any(InterfaceCriteria.class), captor.capture());
        Sort.Order order = captor.getValue().getSort().getOrderFor("checkFrequency");
        assertThat(order).isNotNull();
        assertThat(order.getDirection()).isEqualTo(Sort.Direction.DESC);
    }

    @Test
    void findAll_empty_shouldReturnEmptyList() {
        when(interfaceService.findAll()).thenReturn(List.of());

        ResponseEntity<List<InterfaceDTO>> response = controller.findAll();

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isEmpty();
    }

    @Test
    void findById_shouldReturnInterface() {
        InterfaceDTO dto = sampleInterface(1L, "REST API");
        when(interfaceService.findById(1L)).thenReturn(dto);

        ResponseEntity<InterfaceDTO> response = controller.findById(1L);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().id()).isEqualTo(1L);
        assertThat(response.getBody().name()).isEqualTo("REST API");
    }

    @Test
    void findById_notFound_shouldThrowEntityNotFoundException() {
        when(interfaceService.findById(99L)).thenThrow(new EntityNotFoundException("Interface", 99L));

        assertThatThrownBy(() -> controller.findById(99L))
                .isInstanceOf(EntityNotFoundException.class);
    }

    private InterfaceDTO sampleInterface(Long id, String name) {
        return new InterfaceDTO(id, name, "Description for " + name,
                "https://example.com/api", "REST", InterfaceStatus.ACTIVE, 60,
                OffsetDateTime.now(), OffsetDateTime.now());
    }

}
