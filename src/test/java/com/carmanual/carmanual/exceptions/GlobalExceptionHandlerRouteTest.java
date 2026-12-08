package com.carmanual.carmanual.exceptions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.web.servlet.resource.NoResourceFoundException;

class GlobalExceptionHandlerRouteTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();
    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    @Test
    void missingRouteReturnsStandardNotFoundJson() throws Exception {
        var response = handler.handleRouteNotFound(
                new NoResourceFoundException(HttpMethod.GET, "erro"));

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());

        var body = objectMapper.valueToTree(response.getBody());
        assertNotNull(body.get("timestamp"));
        assertEquals(404, body.get("status").asInt());
        assertEquals("Não encontrado", body.get("error").asText());
        assertEquals("Endpoint não encontrado.", body.get("message").asText());
    }
}
