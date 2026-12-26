package com.vendora.payment.internal;

import java.math.BigDecimal;

/** The same idempotencyKey never refunds twice. */
public record RefundCommand(String chargeRef, BigDecimal amount, String idempotencyKey) {
}
