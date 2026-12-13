package org.myorganization.template.ws.example;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.util.List;

import org.apache.cxf.message.Exchange;
import org.apache.cxf.message.ExchangeImpl;
import org.apache.cxf.message.Message;
import org.apache.cxf.message.MessageImpl;
import org.junit.jupiter.api.Test;
import org.myorganization.template.core.service.InterfaceMonitorService;
import org.myorganization.template.domain.enums.InterfaceLogStatus;
import org.myorganization.template.domain.enums.InterfaceOperationType;

class InterfaceLogInterceptorTest {

    private final InterfaceMonitorService monitor = mock(InterfaceMonitorService.class);

    @Test
    void should_logSuccess_when_invocationCompleted() {
        // given
        Message in = inMessage("GET", "Ana");
        Message out = new MessageImpl();
        out.setContent(List.class, List.of(new GreetingResponse("Hello, Ana!")));
        in.getExchange().setOutMessage(out);

        // when
        InterfaceLogInterceptor.forInChain("REST Greeting", monitor).handleMessage(in);

        // then
        verify(monitor).logOperation(InterfaceOperationType.GET, "REST Greeting", "Ana",
                "{\"message\":\"Hello, Ana!\"}", InterfaceLogStatus.SUCCESS);
    }

    @Test
    void should_logError_when_faultRaised() {
        // given
        Message in = inMessage("POST", "Luis");
        Message fault = new MessageImpl();
        fault.setExchange(in.getExchange());
        fault.setContent(Exception.class, new IllegalStateException("boom"));

        // when
        InterfaceLogInterceptor.forFaultChain("SOAP Greeting", monitor).handleMessage(fault);

        // then
        verify(monitor).logOperation(InterfaceOperationType.POST, "SOAP Greeting", "Luis", "boom",
                InterfaceLogStatus.ERROR);
    }

    @Test
    void should_notPropagate_when_loggingFails() {
        // given
        doThrow(new IllegalStateException("db down")).when(monitor)
                .logOperation(any(), any(), any(), any(), any());
        Message in = inMessage("GET", "Ana");

        // when / then
        assertThatCode(() -> InterfaceLogInterceptor.forInChain("REST Greeting", monitor).handleMessage(in))
                .doesNotThrowAnyException();
    }

    private static Message inMessage(String httpMethod, String param) {
        Message in = new MessageImpl();
        Exchange exchange = new ExchangeImpl();
        exchange.setInMessage(in);
        in.setExchange(exchange);
        in.put(Message.HTTP_REQUEST_METHOD, httpMethod);
        in.setContent(List.class, List.of(param));
        return in;
    }
}
