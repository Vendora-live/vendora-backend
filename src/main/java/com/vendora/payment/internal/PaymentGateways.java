package com.vendora.payment.internal;

import com.vendora.payment.domain.PaymentProvider;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Finds the gateway of a provider (Simple Factory); each one gets its own circuit breaker. */
@Component
public class PaymentGateways {

    private final Map<PaymentProvider, PaymentGateway> gateways = new EnumMap<>(PaymentProvider.class);

    public PaymentGateways(List<PaymentGateway> adapters) {
        adapters.forEach(adapter -> gateways.put(adapter.provider(), new ResilientGateway(adapter)));
    }

    /** Providers that are set up here, Stripe first. */
    public List<PaymentProvider> available() {
        return List.copyOf(gateways.keySet());
    }

    public PaymentGateway get(PaymentProvider provider) {
        PaymentGateway gateway = gateways.get(provider);
        if (gateway == null) {
            throw new IllegalStateException("No payment gateway for " + provider);
        }
        return gateway;
    }
}
