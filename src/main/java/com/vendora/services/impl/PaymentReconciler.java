package com.vendora.services.impl;

import com.stripe.Stripe;
import com.stripe.exception.StripeException;
import com.stripe.model.PaymentIntent;
import com.stripe.model.checkout.Session;
import com.vendora.entities.Payment;
import com.vendora.enums.PaymentStatus;
import com.vendora.repositories.PaymentRepository;
import com.vendora.services.IPaymentService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Lazy;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;

/**
 * Backup for lost Stripe webhooks. If the webhook fails (500, network, the CLI never retries),
 * Stripe has charged the card but our payment stays PENDING. This asks Stripe directly and
 * marks the order paid through the same path the webhook uses. Runs when the buyer taps
 * "Pay" again and every few minutes for recent PENDING payments.
 */
@Component
@Slf4j
public class PaymentReconciler {

    private final PaymentRepository paymentRepository;
    private final IPaymentService paymentService;
    private final TransactionTemplate newTransaction;

    @Value("${stripe.secret.key:}")
    private String stripeSecretKey;

    // @Lazy breaks the PaymentServiceImpl <-> PaymentReconciler cycle.
    public PaymentReconciler(PaymentRepository paymentRepository, @Lazy IPaymentService paymentService,
                             PlatformTransactionManager txManager) {
        this.paymentRepository = paymentRepository;
        this.paymentService = paymentService;
        this.newTransaction = new TransactionTemplate(txManager);
        this.newTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /** True when Stripe says this PENDING payment was paid; the order is then marked PAID. */
    public boolean reconcile(Payment payment) throws StripeException {
        String key = payment.getTransactionKey();
        if (payment.getStatus() != PaymentStatus.PENDING || key == null) return false;
        if (stripeSecretKey != null && !stripeSecretKey.isEmpty()) Stripe.apiKey = stripeSecretKey;

        if (key.startsWith("pi_")) {
            PaymentIntent intent = PaymentIntent.retrieve(key);
            if (!"succeeded".equals(intent.getStatus())) return false;
            markPaid(payment.getOrder().getId(), intent.getId());
            return true;
        }
        if (key.startsWith("cs_")) {
            Session session = Session.retrieve(key);
            if (!"paid".equals(session.getPaymentStatus())) return false;
            markPaid(payment.getOrder().getId(), session.getPaymentIntent());
            return true;
        }
        return false;
    }

    /**
     * Before an unpaid order is cancelled: true when nothing was charged and nothing can be
     * charged any more (open intent cancelled, open checkout expired). False when Stripe has
     * the money (the order is marked paid instead) or a payment is still in flight.
     */
    public boolean closeIfUnpaid(Payment payment) throws StripeException {
        String key = payment.getTransactionKey();
        if (key == null) return true;
        if (stripeSecretKey != null && !stripeSecretKey.isEmpty()) Stripe.apiKey = stripeSecretKey;

        if (key.startsWith("pi_")) {
            PaymentIntent intent = PaymentIntent.retrieve(key);
            switch (intent.getStatus()) {
                case "succeeded" -> {
                    markPaid(payment.getOrder().getId(), intent.getId());
                    return false;
                }
                case "canceled" -> {
                    return true;
                }
                case "processing", "requires_capture" -> {
                    return false;
                }
                default -> {
                    intent.cancel();
                    return true;
                }
            }
        }
        if (key.startsWith("cs_")) {
            Session session = Session.retrieve(key);
            if ("paid".equals(session.getPaymentStatus())) {
                markPaid(payment.getOrder().getId(), session.getPaymentIntent());
                return false;
            }
            if ("open".equals(session.getStatus())) {
                session.expire();
                return true;
            }
            return "expired".equals(session.getStatus());
        }
        return true;
    }

    /**
     * Same effect as a successful webhook: payment SUCCESS, orders PAID, mails sent.
     * Own transaction: callers throw PAYMENT_ALREADY_COMPLETED right after, which must not
     * roll this back.
     */
    public void markPaid(Long orderId, String paymentIntentId) {
        log.warn("[Payment] Order {} was paid at Stripe but still PENDING here (lost webhook?) - marking paid", orderId);
        newTransaction.executeWithoutResult(status ->
                paymentService.updatePaymentStatus(orderId, PaymentStatus.SUCCESS, null, paymentIntentId));
    }

    /** Every 5 minutes: PENDING payments touched between 24 h and 2 min ago. */
    @Scheduled(fixedDelayString = "${app.payments.reconcile-delay-ms:300000}",
            initialDelayString = "${app.payments.reconcile-initial-delay-ms:60000}")
    public void sweep() {
        LocalDateTime now = LocalDateTime.now();
        for (Payment payment : paymentRepository.findByStatusAndUpdatedAtBetween(
                PaymentStatus.PENDING, now.minusHours(24), now.minusMinutes(2))) {
            try {
                reconcile(payment);
            } catch (Exception e) {
                log.warn("[Payment] Reconcile failed for payment {}: {}", payment.getId(), e.getMessage());
            }
        }
    }
}
