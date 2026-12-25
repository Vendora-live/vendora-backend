package com.vendora.payment;

import com.vendora.payment.domain.Payment;
import com.vendora.payment.domain.PaymentProvider;
import com.vendora.payment.domain.PaymentStatus;
import com.vendora.payment.internal.CloseResult;
import com.vendora.payment.internal.PaymentGateway;
import com.vendora.payment.internal.PaymentGateways;
import com.vendora.payment.internal.PaymentPage;
import com.vendora.payment.internal.PaymentPageRepository;
import com.vendora.payment.internal.PaymentRepository;
import com.vendora.payment.internal.ProviderPayment;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Backup for lost webhooks: the provider has charged the card but our payment stays PENDING. This asks the
 * provider and marks the order paid through the same path the webhook uses. Runs when the buyer pays or
 * cancels, and every few minutes for recent PENDING payments.
 */
@Component
@Slf4j
public class PaymentReconciler {

    /** iyzico may report a payment late, so a page is kept a little longer than it can be paid. */
    private static final Duration KEEP_PAGE_FOR = Duration.ofHours(1);

    private final PaymentRepository paymentRepository;
    private final PaymentPageRepository paymentPages;
    private final PaymentCompletion paymentCompletion;
    private final PaymentGateways gateways;
    private final TransactionTemplate newTransaction;

    public PaymentReconciler(PaymentRepository paymentRepository, PaymentPageRepository paymentPages,
                             PaymentCompletion paymentCompletion,
                             PaymentGateways gateways, PlatformTransactionManager txManager) {
        this.paymentRepository = paymentRepository;
        this.paymentPages = paymentPages;
        this.paymentCompletion = paymentCompletion;
        this.gateways = gateways;
        this.newTransaction = new TransactionTemplate(txManager);
        this.newTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /** Asks the provider about this payment; a paid one also completes the order here. */
    public ProviderPayment check(Payment payment) {
        ProviderPayment found = gateways.get(payment.getProvider()).fetch(payment.getTransactionKey());
        if (found.status() == ProviderPayment.Status.PAID) {
            Long orderId = payment.getOrder().getId();
            log.warn("[Payment] Order {} was paid at {} but not yet here (lost webhook?) - completing it", orderId, payment.getProvider());
            markPaid(orderId, payment.getProvider(), found);
        }
        return found;
    }

    /**
     * For pages that cannot be closed: looks whether this one was paid, also when the order no longer waits for it
     * (completePayment then sends the money back). Returns the order, empty when we never opened such a page.
     */
    public Optional<Long> checkPage(PaymentProvider provider, String providerRef) {
        Optional<PaymentPage> page = paymentPages.findByProviderAndProviderRef(provider, providerRef);
        page.ifPresent(this::check);
        return page.map(PaymentPage::getOrderId);
    }

    private void check(PaymentPage page) {
        ProviderPayment found = gateways.get(page.getProvider()).fetch(page.getProviderRef());
        if (found.status() == ProviderPayment.Status.PAID) {
            markPaid(page.getOrderId(), page.getProvider(), found);
        }
        if (found.status() == ProviderPayment.Status.PAID
                || page.getPayableUntil().isBefore(LocalDateTime.now().minus(KEEP_PAGE_FOR))) {
            paymentPages.forget(page.getId());
        }
    }

    /**
     * True when nothing was charged and (unless the provider cannot close payments) nothing can be charged any
     * more. False when the provider has the money, the order is then marked paid, or a payment is in flight.
     */
    public boolean closeIfUnpaid(Payment payment) {
        return closeIfUnpaid(payment, check(payment));
    }

    /** @param found what {@link #check} just returned for this payment */
    public boolean closeIfUnpaid(Payment payment, ProviderPayment found) {
        return switch (found.status()) {
            case PAID, PROCESSING -> false;
            case CLOSED -> true;
            case OPEN -> {
                PaymentGateway gateway = gateways.get(payment.getProvider());
                if (gateway.close(payment.getTransactionKey()) == CloseResult.ALREADY_PAID) {
                    check(payment); // paid while we were asking
                    yield false;
                }
                yield true;
            }
        };
    }

    /** Own transaction: callers throw PAYMENT_ALREADY_COMPLETED right after, which must not roll this back. */
    private void markPaid(Long orderId, PaymentProvider provider, ProviderPayment found) {
        newTransaction.executeWithoutResult(status ->
                paymentCompletion.completePayment(orderId, found.toPaidInfo(provider)));
    }

    /** Every 5 minutes: PENDING payments touched between 24 h and 2 min ago, and all pages that may still be paid. */
    @Scheduled(fixedDelayString = "${app.payments.reconcile-delay-ms:300000}",
            initialDelayString = "${app.payments.reconcile-initial-delay-ms:60000}")
    public void sweep() {
        LocalDateTime now = LocalDateTime.now();
        for (Payment payment : paymentRepository.findByStatusAndUpdatedAtBetween(
                PaymentStatus.PENDING, now.minusHours(24), now.minusMinutes(2))) {
            try {
                check(payment);
            } catch (Exception e) {
                log.warn("[Payment] Reconcile failed for payment {}: {}", payment.getId(), e.getMessage());
            }
        }
        for (PaymentPage page : paymentPages.findAll()) {
            try {
                check(page);
            } catch (Exception e) {
                log.warn("[Payment] Reconcile failed for payment page {}: {}", page.getId(), e.getMessage());
            }
        }
    }
}
