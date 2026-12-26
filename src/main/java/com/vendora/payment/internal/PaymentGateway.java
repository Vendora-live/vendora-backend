package com.vendora.payment.internal;

import com.vendora.payment.PaymentProviderException;
import com.vendora.payment.RefundOutcome;
import com.vendora.payment.domain.PaymentProvider;

import java.util.Map;

/**
 * One payment provider (Adapter). Never call it with the order locked or inside a transaction: it can take
 * seconds. All but {@code refund} and {@code parseWebhook} throw {@link PaymentProviderException}.
 */
public interface PaymentGateway {

    PaymentProvider provider();

    StartedPayment start(PaymentStart request);

    ProviderPayment fetch(String providerRef);

    /** After CLOSED the payment can no longer be paid. */
    CloseResult close(String providerRef);

    /** Never throws for provider errors: see {@link RefundOutcome}. */
    RefundOutcome refund(RefundCommand command);

    /** @throws com.vendora.shared.exception.BaseException PAYMENT_WEBHOOK_INVALID when it is not really from the provider */
    ProviderNotification parseWebhook(String body, Map<String, String> headers);
}
