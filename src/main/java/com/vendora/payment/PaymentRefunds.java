package com.vendora.payment;

import com.vendora.payment.domain.PaymentProvider;
import com.vendora.payment.internal.PaymentGateways;
import com.vendora.payment.internal.RefundCommand;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/** Sends money back through the provider that took it. Slow: never call it inside a transaction. */
@Component
@RequiredArgsConstructor
public class PaymentRefunds {

    private final PaymentGateways gateways;

    public RefundOutcome refund(PaymentProvider provider, String chargeRef, BigDecimal amount, String idempotencyKey) {
        return gateways.get(provider).refund(new RefundCommand(chargeRef, amount, idempotencyKey));
    }
}
