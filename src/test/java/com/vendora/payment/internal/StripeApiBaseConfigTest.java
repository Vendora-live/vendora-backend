package com.vendora.payment.internal;

import com.stripe.Stripe;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class StripeApiBaseConfigTest {

    private String originalBase;

    @BeforeEach
    void rememberBase() {
        originalBase = Stripe.getApiBase();
    }

    @AfterEach
    void restoreBase() {
        Stripe.overrideApiBase(originalBase);
    }

    @Test
    void nonEmptyApiBaseOverridesStripeBase() {
        new StripeApiBaseConfig("http://wiremock:8080");

        assertEquals("http://wiremock:8080", Stripe.getApiBase());
    }

    @Test
    void emptyApiBaseLeavesStripeBaseUntouched() {
        new StripeApiBaseConfig("");

        assertEquals(originalBase, Stripe.getApiBase());
    }
}
