package com.vendora.payment.internal.stripe;

import com.google.gson.JsonParseException;
import com.stripe.StripeClient;
import com.stripe.exception.ApiConnectionException;
import com.stripe.exception.IdempotencyException;
import com.stripe.exception.SignatureVerificationException;
import com.stripe.exception.StripeException;
import com.stripe.model.Event;
import com.stripe.model.PaymentIntent;
import com.stripe.model.Refund;
import com.stripe.model.checkout.Session;
import com.stripe.net.RequestOptions;
import com.stripe.net.Webhook;
import com.stripe.param.PaymentIntentCreateParams;
import com.stripe.param.RefundCreateParams;
import com.stripe.param.checkout.SessionCreateParams;
import com.vendora.payment.PaymentProviderException;
import com.vendora.payment.RefundOutcome;
import com.vendora.payment.domain.PaymentProvider;
import com.vendora.payment.internal.CloseResult;
import com.vendora.payment.internal.PaymentGateway;
import com.vendora.payment.internal.PaymentStart;
import com.vendora.payment.internal.ProviderNotification;
import com.vendora.payment.internal.ProviderPayment;
import com.vendora.payment.internal.ProviderPayment.Status;
import com.vendora.payment.internal.RefundCommand;
import com.vendora.payment.internal.StartedPayment;
import com.vendora.shared.exception.BaseException;
import com.vendora.shared.exception.ErrorMessage;
import com.vendora.shared.exception.MessageType;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.Map;

/**
 * The only class that knows the Stripe SDK. A payment is a Checkout Session ({@code cs_}, web) or a
 * PaymentIntent ({@code pi_}, mobile); that difference stays in here.
 */
@Slf4j
@Component
public class StripeGateway implements PaymentGateway {

    private static final int CONNECT_TIMEOUT_MS = 5_000;
    private static final int READ_TIMEOUT_MS = 20_000;
    private static final String SESSION = "cs_";
    private static final String INTENT = "pi_";
    private static final String ORDER_ID = "orderId";
    private static final String SITE = "site";

    private final StripeClient stripe;
    private final String webhookSecret;
    private final String site;

    /** @param apiBase empty = real Stripe; tests point it at a fake one */
    public StripeGateway(@Value("${stripe.secret.key}") String apiKey,
                         @Value("${stripe.webhook.secret}") String webhookSecret,
                         @Value("${stripe.api-base:}") String apiBase,
                         @Value("${app.frontend.base-url}") String site) {
        StripeClient.StripeClientBuilder builder = StripeClient.builder()
                .setApiKey(apiKey)
                .setConnectTimeout(CONNECT_TIMEOUT_MS)
                .setReadTimeout(READ_TIMEOUT_MS);
        if (!apiBase.isBlank()) {
            builder.setApiBase(apiBase);
        }
        this.stripe = builder.build();
        this.webhookSecret = webhookSecret;
        this.site = site;
    }

    @Override
    public PaymentProvider provider() {
        return PaymentProvider.STRIPE;
    }

    @Override
    public StartedPayment start(PaymentStart request) {
        return call(() -> switch (request.mode()) {
            case WEB_PAGE -> {
                Session session = stripe.checkout().sessions().create(checkoutPage(request));
                yield new StartedPayment(session.getId(), session.getUrl(), null, null);
            }
            case MOBILE_SHEET -> {
                PaymentIntent intent = stripe.paymentIntents().create(PaymentIntentCreateParams.builder()
                        .setAmount(toMinor(request.amount()))
                        .setCurrency(request.currency().toLowerCase(Locale.ROOT))
                        .setReceiptEmail(request.buyer().email())
                        .putAllMetadata(metadata(request))
                        .build());
                yield new StartedPayment(intent.getId(), null, intent.getClientSecret(), null);
            }
        });
    }

    private SessionCreateParams checkoutPage(PaymentStart request) {
        return SessionCreateParams.builder()
                .setMode(SessionCreateParams.Mode.PAYMENT)
                .setSuccessUrl(request.successUrl())
                .setCancelUrl(request.cancelUrl())
                .setCustomerEmail(request.buyer().email())
                .putAllMetadata(metadata(request))
                .setPaymentIntentData(SessionCreateParams.PaymentIntentData.builder()
                        .putAllMetadata(metadata(request))
                        .build())
                .addLineItem(SessionCreateParams.LineItem.builder()
                        .setQuantity(1L)
                        .setPriceData(SessionCreateParams.LineItem.PriceData.builder()
                                .setCurrency(request.currency().toLowerCase(Locale.ROOT))
                                .setUnitAmount(toMinor(request.amount()))
                                .setProductData(SessionCreateParams.LineItem.PriceData.ProductData.builder()
                                        .setName("Order #" + request.orderId())
                                        .build())
                                .build())
                        .build())
                .build();
    }

    private Map<String, String> metadata(PaymentStart request) {
        return Map.of(ORDER_ID, request.orderId().toString(), SITE, site);
    }

    @Override
    public ProviderPayment fetch(String providerRef) {
        if (providerRef.startsWith(INTENT)) {
            return toPayment(call(() -> stripe.paymentIntents().retrieve(providerRef)));
        }
        if (providerRef.startsWith(SESSION)) {
            return toPayment(call(() -> stripe.checkout().sessions().retrieve(providerRef)));
        }
        return ProviderPayment.closed(providerRef); // nothing Stripe could charge
    }

    @Override
    public CloseResult close(String providerRef) {
        try {
            if (providerRef.startsWith(INTENT)) {
                stripe.paymentIntents().cancel(providerRef);
            } else if (providerRef.startsWith(SESSION)) {
                stripe.checkout().sessions().expire(providerRef);
            }
            return CloseResult.CLOSED;
        } catch (StripeException e) {
            if (isOutage(e)) {
                throw PaymentProviderException.unavailable(provider(), e);
            }
            // Not open any more: it was paid or closed a moment ago.
            return switch (fetch(providerRef).status()) {
                case PAID -> CloseResult.ALREADY_PAID;
                case CLOSED -> CloseResult.CLOSED;
                case OPEN, PROCESSING -> throw PaymentProviderException.unavailable(provider(), e);
            };
        }
    }

    @Override
    public RefundOutcome refund(RefundCommand command) {
        try {
            Refund refund = stripe.refunds().create(
                    RefundCreateParams.builder()
                            .setPaymentIntent(command.chargeRef())
                            .setAmount(toMinor(command.amount()))
                            .build(),
                    RequestOptions.builder().setIdempotencyKey(command.idempotencyKey()).build());
            // "pending" is on its way to the bank, Stripe has accepted it.
            if ("failed".equals(refund.getStatus()) || "canceled".equals(refund.getStatus())) {
                return RefundOutcome.rejected("refund " + refund.getStatus());
            }
            return RefundOutcome.succeeded(refund.getId());
        } catch (StripeException e) {
            if ("charge_already_refunded".equals(e.getCode())) {
                return RefundOutcome.succeeded(null);
            }
            String reason = e.getClass().getSimpleName() + " " + e.getCode();
            return isOutage(e) || e instanceof IdempotencyException || Integer.valueOf(409).equals(e.getStatusCode())
                    ? RefundOutcome.unknown(reason) : RefundOutcome.rejected(reason);
        }
    }

    @Override
    public ProviderNotification parseWebhook(String body, Map<String, String> headers) {
        String signature = headers.get("Stripe-Signature");
        if (signature == null) {
            throw invalidWebhook("signature missing");
        }
        Event event;
        try {
            event = Webhook.constructEvent(body, signature, webhookSecret);
        } catch (SignatureVerificationException e) {
            throw invalidWebhook("wrong signature");
        } catch (JsonParseException e) {
            throw invalidWebhook("not a Stripe event");
        }

        return switch (event.getType()) {
            case "checkout.session.completed", "checkout.session.async_payment_succeeded" -> {
                Session session = (Session) event.getData().getObject();
                yield notification(ProviderNotification.Type.PAID, session.getMetadata(), toPayment(session));
            }
            case "checkout.session.expired" -> {
                Session session = (Session) event.getData().getObject();
                yield notification(ProviderNotification.Type.EXPIRED, session.getMetadata(), toPayment(session));
            }
            case "payment_intent.succeeded" -> {
                PaymentIntent intent = (PaymentIntent) event.getData().getObject();
                yield notification(ProviderNotification.Type.PAID, intent.getMetadata(), toPayment(intent));
            }
            default -> ProviderNotification.ignored();
        };
    }

    /**
     * Several installations (local, staging) can share one Stripe account and all get every event, while their
     * order numbers overlap. Payments started before "site" existed are found by PaymentReconciler.
     */
    private ProviderNotification notification(ProviderNotification.Type type, Map<String, String> metadata,
                                              ProviderPayment payment) {
        if (metadata == null || metadata.get(ORDER_ID) == null || !site.equals(metadata.get(SITE))) {
            return ProviderNotification.ignored();
        }
        if (type == ProviderNotification.Type.PAID && payment.status() != Status.PAID) {
            return ProviderNotification.ignored(); // page completed, money not there yet
        }
        return new ProviderNotification(type, Long.valueOf(metadata.get(ORDER_ID)), payment);
    }

    private static ProviderPayment toPayment(PaymentIntent intent) {
        Status status = switch (intent.getStatus()) {
            case "succeeded" -> Status.PAID;
            case "processing", "requires_capture" -> Status.PROCESSING;
            case "canceled" -> Status.CLOSED;
            default -> Status.OPEN;
        };
        Long amount = status == Status.PAID ? intent.getAmountReceived() : intent.getAmount();
        return new ProviderPayment(status, intent.getId(), intent.getId(), fromMinor(amount),
                upper(intent.getCurrency()), intent.getClientSecret());
    }

    private static ProviderPayment toPayment(Session session) {
        Status status;
        if ("paid".equals(session.getPaymentStatus())) {
            status = Status.PAID;
        } else if ("open".equals(session.getStatus())) {
            status = Status.OPEN;
        } else {
            status = "expired".equals(session.getStatus()) ? Status.CLOSED : Status.PROCESSING;
        }
        return new ProviderPayment(status, session.getId(), session.getPaymentIntent(),
                fromMinor(session.getAmountTotal()), upper(session.getCurrency()), null);
    }

    private static long toMinor(BigDecimal amount) {
        return amount.movePointRight(2).longValueExact();
    }

    private static BigDecimal fromMinor(Long minor) {
        return minor == null ? null : BigDecimal.valueOf(minor, 2);
    }

    private static String upper(String currency) {
        return currency == null ? null : currency.toUpperCase(Locale.ROOT);
    }

    private static BaseException invalidWebhook(String why) {
        return new BaseException(new ErrorMessage(MessageType.PAYMENT_WEBHOOK_INVALID, why));
    }

    private interface StripeCall<T> {
        T run() throws StripeException;
    }

    private <T> T call(StripeCall<T> call) {
        try {
            return call.run();
        } catch (StripeException e) {
            log.warn("[Stripe] {} (HTTP {}, code {}, request {})", e.getClass().getSimpleName(), e.getStatusCode(),
                    e.getCode(), e.getRequestId());
            throw isOutage(e) ? PaymentProviderException.unavailable(provider(), e)
                    : PaymentProviderException.refused(provider(), e);
        }
    }

    /** No clear answer or "not now"; everything else is a decision by Stripe. */
    private static boolean isOutage(StripeException e) {
        Integer status = e.getStatusCode();
        return e instanceof ApiConnectionException || status == null || status == 429 || status >= 500;
    }
}
