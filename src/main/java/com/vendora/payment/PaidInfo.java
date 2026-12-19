package com.vendora.payment;

/** What Stripe told us about a payment; a null key keeps the one already stored. */
public record PaidInfo(String transactionKey, String paymentIntentId) {
}
