package org.myorganization.template.ws.example;

import jakarta.jws.WebMethod;
import jakarta.jws.WebParam;
import jakarta.jws.WebService;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

/**
 * Servicio de ejemplo expuesto a la vez como SOAP (JAX-WS) y REST (JAX-RS).
 * <ul>
 *   <li>SOAP: {@code /template/services/soap/greeting?wsdl}</li>
 *   <li>REST: {@code /template/services/rest/greeting/{name}}</li>
 * </ul>
 */
@WebService(name = "GreetingService", targetNamespace = GreetingService.NAMESPACE)
@Path("/greeting")
public interface GreetingService {

    String NAMESPACE = "http://template.myorganization.org/ws/example";

    @WebMethod(operationName = "greet")
    @GET
    @Path("/{name}")
    @Produces({MediaType.APPLICATION_JSON, MediaType.APPLICATION_XML})
    GreetingResponse greet(@WebParam(name = "name") @PathParam("name") String name);
}
