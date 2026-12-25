package com.vendora.payment.internal;

import java.time.Duration;

/** @param payableFor set when the payment cannot be closed: it stays payable this long; null = close() works */
public record StartedPayment(String providerRef, String redirectUrl, String clientSecret, Duration payableFor) {
}
