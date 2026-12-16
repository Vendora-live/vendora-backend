package com.vendora.integration;

import com.vendora.account.domain.AuthProvider;
import com.vendora.account.domain.User;
import com.vendora.account.dto.DtoRegisterRequest;
import com.vendora.account.security.OAuthUserProvisioner;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Characterization: every new account (form registration, social sign-in) starts with exactly one empty cart. */
class AccountCartCreationIntegrationTest extends BaseIntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private OAuthUserProvisioner provisioner;

    private void assertOneEmptyCart(Long userId) {
        assertEquals(1, jdbc.queryForObject("select count(*) from carts where user_id = ?", Integer.class, userId));
        assertEquals(0, new BigDecimal("0").compareTo(
                jdbc.queryForObject("select total_price from carts where user_id = ?", BigDecimal.class, userId)));
        assertNull(jdbc.queryForObject("select applied_coupon_code from carts where user_id = ?", String.class, userId));
        assertEquals(0, jdbc.queryForObject("select count(*) from cart_items ci join carts c on c.id = ci.cart_id "
                + "where c.user_id = ?", Integer.class, userId));
    }

    /** The register limit (10 per hour per IP) is shared by every test class, so each call gets its own IP. */
    private ResponseEntity<String> register(DtoRegisterRequest req) {
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-Real-IP", "10." + (int) (Math.random() * 250) + "." + (int) (Math.random() * 250) + "." + (int) (Math.random() * 250));
        return restTemplate.exchange("/api/auth/register", HttpMethod.POST, new HttpEntity<>(req, headers), String.class);
    }

    @Test
    void registration_creates_an_empty_cart() {
        String email = uid() + "@test.com";
        DtoRegisterRequest req = new DtoRegisterRequest(email, "Ali", "Veli", "password123", 0, null, null, null);

        ResponseEntity<String> response = register(req);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertOneEmptyCart(userRepository.findByEmail(email).orElseThrow().getId());
    }

    @Test
    void social_sign_in_provisioning_creates_an_empty_cart_once() {
        String email = uid() + "@test.com";

        User created = provisioner.findOrCreate(email, AuthProvider.GOOGLE, "Ada", "Lovelace");
        provisioner.findOrCreate(email, AuthProvider.GOOGLE, "Ada", "Lovelace");

        assertOneEmptyCart(created.getId());
    }
}
