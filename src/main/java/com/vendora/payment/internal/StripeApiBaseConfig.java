package com.vendora.payment.internal;

import com.stripe.Stripe;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;

/** Empty (default) = real Stripe. Set only to point the SDK at a fake Stripe (E2E tests). */
@Configuration
public class StripeApiBaseConfig {

    public StripeApiBaseConfig(@Value("${stripe.api-base:}") String apiBase) {
        if (!apiBase.isBlank()) {
            Stripe.overrideApiBase(apiBase);
        }
    }
}
