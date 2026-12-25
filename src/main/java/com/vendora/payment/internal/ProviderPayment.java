package com.vendora.payment.internal;

import com.vendora.payment.PaidInfo;
import com.vendora.payment.domain.PaymentProvider;

import java.math.BigDecimal;

/**
 * What the provider says about a payment.
 *
 * @param providerRef  the reference the payment was started with; null when the provider did not repeat it
 * @param chargeRef    the charge itself, needed for a refund
 * @param clientSecret only for payments made inside the app
 */
public record ProviderPayment(Status status, String providerRef, String chargeRef, BigDecimal amount,
                              String currency, String clientSecret) {

    /** OPEN can still be paid, PROCESSING was paid but is not final, CLOSED can never be paid. */
    public enum Status { PAID, OPEN, PROCESSING, CLOSED }

    public static ProviderPayment closed(String providerRef) {
        return new ProviderPayment(Status.CLOSED, providerRef, null, null, null, null);
    }

    public PaidInfo toPaidInfo(PaymentProvider provider) {
        return new PaidInfo(provider, providerRef, chargeRef, amount, currency);
    }
}
