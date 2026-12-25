package com.vendora.payment.internal;

public record StartedPayment(String providerRef, String redirectUrl, String clientSecret) {
}
