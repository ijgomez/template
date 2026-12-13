package org.myorganization.template.ws.example;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;
import org.myorganization.template.core.service.InterfaceRegistrationService;

class InterfaceRegistrarTest {

    @Test
    void should_registerSoapAndRestInterfaces_when_applicationReady() {
        // given
        InterfaceRegistrationService registration = mock(InterfaceRegistrationService.class);

        // when
        new InterfaceRegistrar(registration).register();

        // then
        verify(registration).register(WebServicesConfig.SOAP_INTERFACE_NAME,
                "Servicio SOAP de ejemplo (greeting)", InterfaceRegistrar.SOAP_URL, "SOAP");
        verify(registration).register(WebServicesConfig.REST_INTERFACE_NAME,
                "Servicio REST de ejemplo (greeting)", InterfaceRegistrar.REST_URL, "REST");
    }
}
