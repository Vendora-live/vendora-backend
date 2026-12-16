package com.vendora.integration;

import com.vendora.account.dto.DtoRegisterRequest;
import com.vendora.cart.domain.Cart;
import com.vendora.cart.internal.CartRepository;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/** Characterization: if the new user's cart cannot be created, the whole registration rolls back. */
class RegistrationRollbackIntegrationTest extends BaseIntegrationTest {

    @SpyBean
    private CartRepository cartSpy;

    /** The register limit (10 per hour per IP) is shared by every test class, so each call gets its own IP. */
    private ResponseEntity<String> register(DtoRegisterRequest req) {
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-Real-IP", "10." + (int) (Math.random() * 250) + "." + (int) (Math.random() * 250) + "." + (int) (Math.random() * 250));
        return restTemplate.exchange("/api/auth/register", HttpMethod.POST, new HttpEntity<>(req, headers), String.class);
    }

    @Test
    void failing_cart_creation_rolls_back_the_registration() {
        String email = uid() + "@test.com";
        doThrow(new IllegalStateException("cart store down")).when(cartSpy).save(any(Cart.class));
        DtoRegisterRequest req = new DtoRegisterRequest(email, "Ali", "Veli", "password123", 0, null, null, null);

        ResponseEntity<String> response = register(req);

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
        assertTrue(userRepository.findByEmail(email).isEmpty());
        verify(accountMailer, never()).sendVerificationEmail(any(), any(), any());
    }
}
