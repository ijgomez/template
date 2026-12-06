package org.myorganization.template.ws.example;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class GreetingServiceImplTest {

    private final GreetingServiceImpl service = new GreetingServiceImpl();

    @Test
    void should_greetByName_when_nameProvided() {
        // when
        GreetingResponse response = service.greet("  Ana ");

        // then
        assertThat(response.getMessage()).isEqualTo("Hello, Ana!");
    }

    @Test
    void should_greetWorld_when_nameBlank() {
        // when
        GreetingResponse response = service.greet(" ");

        // then
        assertThat(response.getMessage()).isEqualTo("Hello, world!");
    }
}
