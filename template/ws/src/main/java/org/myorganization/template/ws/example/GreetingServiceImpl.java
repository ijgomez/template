package org.myorganization.template.ws.example;

import jakarta.jws.WebService;

import org.springframework.stereotype.Service;

/**
 * Implementación del servicio de ejemplo. Solo demuestra la exposición dual SOAP/REST;
 * la lógica de negocio real debe delegarse a {@code core}.
 */
@Service
@WebService(
        endpointInterface = "org.myorganization.template.ws.example.GreetingService",
        serviceName = "GreetingService",
        targetNamespace = GreetingService.NAMESPACE)
public class GreetingServiceImpl implements GreetingService {

    @Override
    public GreetingResponse greet(String name) {
        String who = (name == null || name.isBlank()) ? "world" : name.strip();
        return new GreetingResponse("Hello, " + who + "!");
    }
}
