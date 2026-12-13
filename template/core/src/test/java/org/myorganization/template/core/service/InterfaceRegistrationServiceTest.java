package org.myorganization.template.core.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.myorganization.template.core.repository.InterfaceRepository;
import org.myorganization.template.domain.entity.Interface;
import org.myorganization.template.domain.enums.InterfaceStatus;

class InterfaceRegistrationServiceTest {

    private final InterfaceRepository repository = mock(InterfaceRepository.class);
    private final InterfaceRegistrationService service = new InterfaceRegistrationService(repository);

    @Test
    void should_createInterface_when_nameNotRegistered() {
        // given
        when(repository.findFirstByName("X")).thenReturn(Optional.empty());

        // when
        service.register("X", "desc", "/url", "SOAP");

        // then
        ArgumentCaptor<Interface> captor = ArgumentCaptor.forClass(Interface.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getName()).isEqualTo("X");
        assertThat(captor.getValue().getProtocol()).isEqualTo("SOAP");
        assertThat(captor.getValue().getStatus()).isEqualTo(InterfaceStatus.ACTIVE);
        assertThat(captor.getValue().getCheckFrequency()).isEqualTo(60);
    }

    @Test
    void should_updateExisting_when_nameAlreadyRegistered() {
        // given
        Interface existing = new Interface();
        existing.setName("X");
        existing.setStatus(InterfaceStatus.INACTIVE);
        when(repository.findFirstByName("X")).thenReturn(Optional.of(existing));

        // when
        service.register("X", "desc", "/url2", "SOAP");

        // then
        verify(repository).save(existing);
        assertThat(existing.getUrl()).isEqualTo("/url2");
        assertThat(existing.getStatus()).isEqualTo(InterfaceStatus.ACTIVE);
    }
}
