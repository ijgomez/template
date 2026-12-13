package org.myorganization.template.ws.example;

import java.util.List;

import org.apache.cxf.message.Exchange;
import org.apache.cxf.message.Message;
import org.apache.cxf.interceptor.OutgoingChainInterceptor;
import org.apache.cxf.phase.AbstractPhaseInterceptor;
import org.apache.cxf.phase.Phase;
import org.myorganization.template.core.service.InterfaceMonitorService;
import org.myorganization.template.domain.enums.InterfaceLogStatus;
import org.myorganization.template.domain.enums.InterfaceOperationType;

import jakarta.ws.rs.core.Response;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;


import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Interceptor CXF que registra en {@code interface_log} cada invocación de un endpoint
 * (SOAP o REST) sin tocar la implementación del servicio.
 * <p>
 * Se usan dos instancias por endpoint:
 * <ul>
 *   <li>{@link #forInChain}: cadena de entrada, fase {@code POST_INVOKE}, justo antes de enviar
 *       la respuesta (el contenido de salida aún son los objetos devueltos por el servicio).</li>
 *   <li>{@link #forFaultChain}: cadena de fallo, cuando la petición o la invocación fallan.</li>
 * </ul>
 */
public class InterfaceLogInterceptor extends AbstractPhaseInterceptor<Message> {

    private static final Logger LOG = LoggerFactory.getLogger(InterfaceLogInterceptor.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final String interfaceName;
    private final InterfaceMonitorService monitorService;

    private InterfaceLogInterceptor(String phase, String interfaceName, InterfaceMonitorService monitorService) {
        super(phase);
        this.interfaceName = interfaceName;
        this.monitorService = monitorService;
    }

    /** Interceptor para la cadena de entrada (invocaciones correctas). */
    public static InterfaceLogInterceptor forInChain(String interfaceName, InterfaceMonitorService monitorService) {
        InterfaceLogInterceptor interceptor = new InterfaceLogInterceptor(Phase.POST_INVOKE, interfaceName, monitorService);
        // antes de enviar la respuesta: si no, el cliente la recibe antes de que el log esté guardado
        interceptor.addBefore(OutgoingChainInterceptor.class.getName());
        return interceptor;
    }

    /** Interceptor para la cadena de fallo (peticiones o invocaciones con error). */
    public static InterfaceLogInterceptor forFaultChain(String interfaceName, InterfaceMonitorService monitorService) {
        return new InterfaceLogInterceptor(Phase.SETUP, interfaceName, monitorService);
    }

    @Override
    public void handleMessage(Message message) {
        try {
            Exchange exchange = message.getExchange();
            Throwable error = message.getContent(Exception.class);
            if (error == null) {
                error = exchange.get(Exception.class);
            }
            Message in = exchange.getInMessage();
            String request = toPayload(in == null ? null : in.getContent(List.class));
            if (error == null) {
                Message out = exchange.getOutMessage();
                monitorService.logOperation(operationType(in), interfaceName, request,
                        toPayload(out == null ? null : out.getContent(List.class)), InterfaceLogStatus.SUCCESS);
            } else {
                monitorService.logOperation(operationType(in), interfaceName, request,
                        String.valueOf(error.getMessage()), InterfaceLogStatus.ERROR);
            }
        } catch (RuntimeException e) {
            // un fallo de trazabilidad no debe impedir la respuesta del servicio
            LOG.warn("No se pudo registrar la invocación de {}: {}", interfaceName, e.getMessage());
        }
    }

    private static InterfaceOperationType operationType(Message in) {
        Object method = in == null ? null : in.get(Message.HTTP_REQUEST_METHOD);
        if (method != null) {
            try {
                return InterfaceOperationType.valueOf(method.toString());
            } catch (IllegalArgumentException ignored) {
                // método HTTP no soportado por el enum: se usa POST
            }
        }
        return InterfaceOperationType.POST;
    }

    private static String toPayload(List<?> content) {
        if (content == null || content.isEmpty()) {
            return null;
        }
        Object value = content.size() == 1 ? content.get(0) : content;
        if (value instanceof Response response) {
            value = response.getEntity();
        }
        if (value == null) {
            return null;
        }
        if (value instanceof CharSequence) {
            return value.toString();
        }
        try {
            return MAPPER.writeValueAsString(value);
        } catch (Exception e) {
            return value.toString();
        }
    }
}
