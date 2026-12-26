package com.vendora.payment.domain;

/** Who takes the money. Stored with each payment, so a refund goes back the same way. */
public enum PaymentProvider {

    STRIPE,
    IYZICO
}
