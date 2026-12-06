package org.myorganization.template.ws.example;

import jakarta.xml.bind.annotation.XmlAccessType;
import jakarta.xml.bind.annotation.XmlAccessorType;
import jakarta.xml.bind.annotation.XmlRootElement;

/**
 * Respuesta del servicio de ejemplo. Se serializa como XML (SOAP/REST) o JSON (REST).
 */
@XmlRootElement(name = "greetingResponse")
@XmlAccessorType(XmlAccessType.FIELD)
public class GreetingResponse {

    private String message;

    public GreetingResponse() {
        // requerido por JAXB/Jackson
    }

    public GreetingResponse(String message) {
        this.message = message;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }
}
