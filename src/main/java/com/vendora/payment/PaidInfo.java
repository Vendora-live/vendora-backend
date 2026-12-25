package com.vendora.payment;

import com.vendora.payment.domain.PaymentProvider;

import java.math.BigDecimal;

/**
 * What the provider told us about a received payment.
 *
 * @param transactionKey  the reference the payment was started with; null keeps the stored one
 * @param paymentIntentId the charge itself (refunds need it); tells a repeat from a second payment
 */
public record PaidInfo(PaymentProvider provider, String transactionKey, String paymentIntentId,
                       BigDecimal amount, String currency) {
}
