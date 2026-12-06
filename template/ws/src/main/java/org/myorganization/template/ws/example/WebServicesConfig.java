package org.myorganization.template.ws.example;

import java.util.List;

import com.fasterxml.jackson.jakarta.rs.json.JacksonJsonProvider;
import org.apache.cxf.Bus;
import org.apache.cxf.endpoint.Server;
import org.apache.cxf.jaxrs.JAXRSServerFactoryBean;
import org.apache.cxf.jaxws.EndpointImpl;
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

    @Bean
    EndpointImpl soapGreetingEndpoint(Bus bus, GreetingServiceImpl service) {
        EndpointImpl endpoint = new EndpointImpl(bus, service);
        endpoint.publish("/soap/greeting");
        return endpoint;
    }

    @Bean
    Server restGreetingServer(Bus bus, GreetingServiceImpl service) {
        JAXRSServerFactoryBean factory = new JAXRSServerFactoryBean();
        factory.setBus(bus);
        factory.setAddress("/rest");
        factory.setServiceBean(service);
        factory.setProviders(List.of(new JacksonJsonProvider()));
        return factory.create();
    }
}
