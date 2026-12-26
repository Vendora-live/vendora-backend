package com.vendora.payment.internal;

import com.vendora.payment.PaymentProviderException;
import com.vendora.payment.RefundOutcome;
import com.vendora.payment.domain.PaymentProvider;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;

import java.time.Duration;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Decorator with a circuit breaker: when a provider keeps failing, callers get "unavailable" at once instead
 * of waiting for its timeout. Only {@code fetch} is repeated; repeating a start or a refund could cost money.
 */
class ResilientGateway implements PaymentGateway {

    private final PaymentGateway provider;
    private final CircuitBreaker breaker;
    private final Retry readRetry;

    ResilientGateway(PaymentGateway provider) {
        this.provider = provider;
        String name = provider.provider().name();
        this.breaker = CircuitBreaker.of(name, CircuitBreakerConfig.custom()
                .slidingWindowSize(10)
                .minimumNumberOfCalls(5)
                .failureRateThreshold(50)
                .waitDurationInOpenState(Duration.ofSeconds(30))
                .permittedNumberOfCallsInHalfOpenState(2)
                .recordException(ResilientGateway::isOutage) // a refusal is an answer: the provider is up
                .recordResult(result -> result instanceof RefundOutcome outcome
                        && outcome.result() == RefundOutcome.Result.UNKNOWN)
                .build());
        this.readRetry = Retry.of(name, RetryConfig.custom()
                .maxAttempts(2)
                .waitDuration(Duration.ofMillis(200))
                .retryOnException(ResilientGateway::isOutage)
                .build());
    }

    private static boolean isOutage(Throwable e) {
        return !(e instanceof PaymentProviderException failure) || failure.isOutage();
    }

    @Override
    public PaymentProvider provider() {
        return provider.provider();
    }

    @Override
    public StartedPayment start(PaymentStart request) {
        return guarded(() -> provider.start(request));
    }

    @Override
    public ProviderPayment fetch(String providerRef) {
        return guarded(Retry.decorateSupplier(readRetry, () -> provider.fetch(providerRef)));
    }

    @Override
    public CloseResult close(String providerRef) {
        return guarded(() -> provider.close(providerRef));
    }

    @Override
    public RefundOutcome refund(RefundCommand command) {
        try {
            return breaker.executeSupplier(() -> provider.refund(command));
        } catch (CallNotPermittedException e) {
            return RefundOutcome.unknown("circuit open"); // not sent; the same key is tried again later
        }
    }

    @Override
    public ProviderNotification parseWebhook(String body, Map<String, String> headers) {
        return provider.parseWebhook(body, headers); // no network call
    }

    private <T> T guarded(Supplier<T> call) {
        try {
            return breaker.executeSupplier(call);
        } catch (CallNotPermittedException e) {
            throw PaymentProviderException.unavailable(provider(), e);
        }
    }
}
