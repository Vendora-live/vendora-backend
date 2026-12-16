package com.vendora.shared.handler;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.vendora.shared.exception.BaseException;
import com.vendora.shared.exception.ErrorMessage;
import com.vendora.shared.exception.MessageType;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.context.request.ServletWebRequest;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();
    private final ServletWebRequest request = new ServletWebRequest(new MockHttpServletRequest("GET", "/api/x"));

    @SuppressWarnings("unused")
    private void dummy(String body) {
    }

    @Test
    void base_exception_keeps_message_status_and_adds_error_key() {
        BaseException ex = new BaseException(new ErrorMessage(MessageType.COUPON_EXPIRED, null));

        ResponseEntity<ApiError<?>> response = handler.handleBaseException(ex, request);

        assertEquals(400, response.getStatusCode().value());
        assertEquals(MessageType.COUPON_EXPIRED.getMessage(), response.getBody().getException().getMessage());
        assertEquals("COUPON_EXPIRED", response.getBody().getException().getErrorKey());
    }

    @Test
    void too_many_attempts_maps_to_429_with_error_key() {
        BaseException ex = new BaseException(new ErrorMessage(MessageType.TOO_MANY_ATTEMPTS, null));

        ResponseEntity<ApiError<?>> response = handler.handleBaseException(ex, request);

        assertEquals(429, response.getStatusCode().value());
        assertEquals(429, response.getBody().getStatus());
        assertEquals("TOO_MANY_ATTEMPTS", response.getBody().getException().getErrorKey());
    }

    @Test
    void base_exception_with_static_detail_keeps_prepared_message() {
        BaseException ex = new BaseException(new ErrorMessage(MessageType.USER_NOT_FOUND, "42"));

        ApiError<?> body = handler.handleBaseException(ex, request).getBody();

        assertEquals(MessageType.USER_NOT_FOUND.getMessage() + " : 42", body.getException().getMessage());
        assertEquals("USER_NOT_FOUND", body.getException().getErrorKey());
    }

    @Test
    void json_contract_exposes_exception_error_key() throws java.lang.Exception {
        BaseException ex = new BaseException(new ErrorMessage(MessageType.COUPON_EXPIRED, null));
        ApiError<?> body = handler.handleBaseException(ex, request).getBody();

        JsonNode json = new ObjectMapper().registerModule(new JavaTimeModule()).valueToTree(body);

        assertEquals("COUPON_EXPIRED", json.at("/exception/errorKey").asText());
        assertEquals(MessageType.COUPON_EXPIRED.getMessage(), json.at("/exception/message").asText());
    }

    @Test
    void validation_error_gets_validation_error_key_and_field_map_message() throws java.lang.Exception {
        BeanPropertyBindingResult binding = new BeanPropertyBindingResult(new Object(), "obj");
        binding.addError(new FieldError("obj", "email", "must not be blank"));
        MethodParameter param = new MethodParameter(getClass().getDeclaredMethod("dummy", String.class), 0);

        ResponseEntity<ApiError<Map<String, java.util.List<String>>>> response =
                handler.handleMethodArgumentNotValidException(new MethodArgumentNotValidException(param, binding), request);

        assertEquals(400, response.getStatusCode().value());
        assertEquals("VALIDATION_ERROR", response.getBody().getException().getErrorKey());
        assertEquals(java.util.List.of("must not be blank"), response.getBody().getException().getMessage().get("email"));
    }

    @Test
    void create_api_error_without_key_leaves_error_key_null() {
        ApiError<String> error = handler.createApiError("boom", request, org.springframework.http.HttpStatus.BAD_REQUEST);

        assertNull(error.getException().getErrorKey());
        assertEquals("boom", error.getException().getMessage());
    }
}
