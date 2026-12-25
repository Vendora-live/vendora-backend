package com.vendora.payment.internal;

public record ProviderNotification(Type type, Long orderId, ProviderPayment payment) {

    public enum Type { PAID, EXPIRED, IGNORED }

    public static ProviderNotification ignored() {
        return new ProviderNotification(Type.IGNORED, null, null);
    }
}
