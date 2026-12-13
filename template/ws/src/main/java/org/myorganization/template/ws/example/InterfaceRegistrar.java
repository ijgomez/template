package org.myorganization.template.ws.example;

import org.myorganization.template.core.service.InterfaceRegistrationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Registra en la tabla {@code interface} los endpoints SOAP ({@code /soap/greeting}) y
 * REST ({@code /rest/greeting}) una vez la aplicación (y por tanto CXF) está arrancada.
 */
@Component
public class InterfaceRegistrar {

    static final String SOAP_URL = "/services/soap/greeting?wsdl";
    static final String REST_URL = "/services/rest/greeting";

    private static final Logger LOG = LoggerFactory.getLogger(InterfaceRegistrar.class);

    private final InterfaceRegistrationService registrationService;

    public InterfaceRegistrar(InterfaceRegistrationService registrationService) {
        this.registrationService = registrationService;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void register() {
        try {
            registrationService.register(WebServicesConfig.SOAP_INTERFACE_NAME,
                    "Servicio SOAP de ejemplo (greeting)", SOAP_URL, "SOAP");
            registrationService.register(WebServicesConfig.REST_INTERFACE_NAME,
                    "Servicio REST de ejemplo (greeting)", REST_URL, "REST");
        } catch (RuntimeException e) {
            LOG.warn("No se pudieron registrar las interfaces de ejemplo: {}", e.getMessage(), e);
        }
    }
}
