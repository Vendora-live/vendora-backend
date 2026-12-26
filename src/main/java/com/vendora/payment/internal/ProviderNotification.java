package com.vendora.payment.internal;

public record ProviderNotification(Type type, Long orderId, ProviderPayment payment) {

    public enum Type { PAID, EXPIRED, LOOK, IGNORED }

    /** Something happened to this payment: ask the provider what. */
    public static ProviderNotification look(String providerRef) {
        return new ProviderNotification(Type.LOOK, null,
                new ProviderPayment(ProviderPayment.Status.OPEN, providerRef, null, null, null, null));
    }

    public static ProviderNotification ignored() {
        return new ProviderNotification(Type.IGNORED, null, null);
    }
}
