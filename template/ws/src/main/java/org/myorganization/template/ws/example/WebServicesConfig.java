package org.myorganization.template.ws.example;

import java.util.List;

import com.fasterxml.jackson.jakarta.rs.json.JacksonJsonProvider;
import org.apache.cxf.Bus;
import org.apache.cxf.endpoint.Server;
import org.apache.cxf.jaxrs.JAXRSServerFactoryBean;
import org.apache.cxf.jaxws.EndpointImpl;
import org.myorganization.template.core.service.InterfaceMonitorService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Publica {@link GreetingService} con Apache CXF como SOAP y REST.
 * CXFServlet se monta en {@code /services} (cxf.path por defecto) y la aplicación
 * usa el context-path {@code /template}, de modo que las URL son:
 * <ul>
 *   <li>{@code http://localhost:8080/template/services/soap/greeting?wsdl}</li>
 *   <li>{@code http://localhost:8080/template/services/rest/greeting/{name}}</li>
 * </ul>
 */
@Configuration
public class WebServicesConfig {

    /** Nombre con el que el endpoint SOAP se registra en {@code interface} / {@code interface_log}. */
    public static final String SOAP_INTERFACE_NAME = "SOAP Greeting";
    /** Nombre con el que el endpoint REST se registra en {@code interface} / {@code interface_log}. */
    public static final String REST_INTERFACE_NAME = "REST Greeting";

    @Bean
    EndpointImpl soapGreetingEndpoint(Bus bus, GreetingServiceImpl service, InterfaceMonitorService monitorService) {
        EndpointImpl endpoint = new EndpointImpl(bus, service);
        endpoint.getInInterceptors().add(InterfaceLogInterceptor.forInChain(SOAP_INTERFACE_NAME, monitorService));
        endpoint.getOutFaultInterceptors().add(InterfaceLogInterceptor.forFaultChain(SOAP_INTERFACE_NAME, monitorService));
        endpoint.publish("/soap/greeting");
        return endpoint;
    }

    @Bean
    Server restGreetingServer(Bus bus, GreetingServiceImpl service, InterfaceMonitorService monitorService) {
        JAXRSServerFactoryBean factory = new JAXRSServerFactoryBean();
        factory.getInInterceptors().add(InterfaceLogInterceptor.forInChain(REST_INTERFACE_NAME, monitorService));
        factory.getOutFaultInterceptors().add(InterfaceLogInterceptor.forFaultChain(REST_INTERFACE_NAME, monitorService));
        factory.setBus(bus);
        factory.setAddress("/rest");
        factory.setServiceBean(service);
        factory.setProviders(List.of(new JacksonJsonProvider()));
        return factory.create();
    }
}
