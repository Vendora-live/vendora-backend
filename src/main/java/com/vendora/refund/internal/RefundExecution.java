package com.vendora.refund.internal;

import com.vendora.catalog.IProductService;
import com.vendora.order.IOrderService;
import com.vendora.order.domain.Order;
import com.vendora.payment.PaymentRecords;
import com.vendora.payment.PaymentRefunds;
import com.vendora.payment.RefundOutcome;
import com.vendora.payment.domain.Payment;
import com.vendora.payment.domain.PaymentProvider;
import com.vendora.payment.domain.PaymentStatus;
import com.vendora.refund.RefundDecided;
import com.vendora.refund.domain.RefundRequest;
import com.vendora.refund.domain.RefundRequestStatus;
import jakarta.persistence.EntityManager;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;

/**
 * Sends an APPROVED refund to the provider and records the answer. The call is outside any transaction, so a
 * crash or timeout leaves the refund APPROVED ("money on its way") and the job below asks again with the SAME
 * key, which can never refund twice.
 */
@Slf4j
@Component
public class RefundExecution {

    /** Younger refunds are still waiting for their first answer. */
    private static final Duration ASK_AGAIN_AFTER = Duration.ofMinutes(2);
    /** Stripe may forget a key after 24 h; from then on the same key could refund twice. */
    private static final Duration KEY_IS_SAFE_FOR = Duration.ofHours(23);

    private final RefundRequestRepository refundRequestRepository;
    private final IOrderService orderService;
    private final IProductService productService;
    private final PaymentRecords paymentRecords;
    private final PaymentRefunds paymentRefunds;
    private final ApplicationEventPublisher events;
    private final EntityManager entityManager;
    private final TransactionTemplate transaction;

    RefundExecution(RefundRequestRepository refundRequestRepository, IOrderService orderService,
                    IProductService productService, PaymentRecords paymentRecords, PaymentRefunds paymentRefunds,
                    ApplicationEventPublisher events, EntityManager entityManager, PlatformTransactionManager txManager) {
        this.refundRequestRepository = refundRequestRepository;
        this.orderService = orderService;
        this.productService = productService;
        this.paymentRecords = paymentRecords;
        this.paymentRefunds = paymentRefunds;
        this.events = events;
        this.entityManager = entityManager;
        this.transaction = new TransactionTemplate(txManager);
    }

    record Instruction(Long refundId, Long masterOrderId, PaymentProvider provider, String chargeRef,
                       BigDecimal amount, int attempt) {

        static Instruction of(RefundRequest refund, Payment payment) {
            return new Instruction(refund.getId(), payment.getOrder().getId(), payment.getProvider(),
                    payment.getPaymentIntentId(), refund.getRefundAmount(), refund.getAttempt());
        }

        String idempotencyKey() {
            return "refund-" + refundId + "-" + attempt;
        }
    }

    RefundOutcome execute(Instruction instruction) {
        RefundOutcome outcome = instruction.amount().signum() == 0
                ? RefundOutcome.succeeded(null) // the item was free: only stock and status change
                : paymentRefunds.refund(instruction.provider(), instruction.chargeRef(),
                        instruction.amount(), instruction.idempotencyKey());
        switch (outcome.result()) {
            case SUCCEEDED -> transaction.executeWithoutResult(status -> finish(instruction, outcome));
            case REJECTED -> {
                log.warn("[Refund] Request {} was refused by {}: {}", instruction.refundId(), instruction.provider(), outcome.reason());
                transaction.executeWithoutResult(status -> finish(instruction, outcome));
            }
            case UNKNOWN -> log.warn("[Refund] Request {} has no clear answer from {} yet: {}",
                    instruction.refundId(), instruction.provider(), outcome.reason());
        }
        return outcome;
    }

    private void finish(Instruction instruction, RefundOutcome outcome) {
        Order master = orderService.lockMasterOrder(instruction.masterOrderId());
        RefundRequest refund = refundRequestRepository.findById(instruction.refundId()).orElseThrow();
        entityManager.refresh(refund);
        if (refund.getStatus() != RefundRequestStatus.APPROVED || refund.getAttempt() != instruction.attempt()) {
            return; // the job and the seller's request both got the answer; the first one recorded it
        }
        refund.setProcessingSince(null);
        if (outcome.result() == RefundOutcome.Result.REJECTED) {
            refund.setStatus(RefundRequestStatus.FAILED);
            refundRequestRepository.save(refund);
            return;
        }
        refund.setStatus(RefundRequestStatus.REFUNDED);
        refund.setProviderRefundId(outcome.providerRefundId());
        refundRequestRepository.save(refund);

        productService.increaseStock(refund.getOrderItem().getProduct().getId(), refund.getOrderItem().getQuantity());
        updateSubOrder(refund.getSubOrder());
        updatePayment(master);
        events.publishEvent(RefundDecided.of(refund.getId(), refund.getStatus()));
    }

    private void updateSubOrder(Order subOrder) {
        long refundedItems = refundRequestRepository.countRefundedBySubOrderId(subOrder.getId());
        subOrder.markRefunded(refundedItems >= subOrder.getOrderItems().size()); // the master follows
    }

    private void updatePayment(Order master) {
        Payment payment = paymentRecords.findCurrent(master.getId()).orElseThrow();
        BigDecimal refunded = refundRequestRepository.sumRefundedAmountByMasterOrderId(master.getId());
        if (refunded.signum() == 0 && payment.getAmount().signum() > 0) {
            return; // only a free item came back
        }
        payment.setStatus(refunded.compareTo(payment.getAmount()) >= 0
                ? PaymentStatus.REFUNDED : PaymentStatus.PARTIALLY_REFUNDED);
        paymentRecords.save(payment);
    }

    /** Refunds whose answer never arrived (timeout, provider down, crash). */
    @Scheduled(fixedDelayString = "${app.refunds.finish-delay-ms:60000}",
            initialDelayString = "${app.refunds.finish-initial-delay-ms:60000}")
    public void finishWaiting() {
        for (Long refundId : refundRequestRepository.findWaitingSince(LocalDateTime.now().minus(ASK_AGAIN_AFTER))) {
            try {
                Instruction instruction = transaction.execute(status -> prepareAgain(refundId));
                if (instruction != null) {
                    execute(instruction);
                }
            } catch (Exception e) {
                log.warn("[Refund] Could not finish request {}: {}", refundId, e.getMessage());
            }
        }
    }

    private Instruction prepareAgain(Long refundId) {
        Long masterOrderId = refundRequestRepository.findMasterOrderId(refundId).orElseThrow();
        orderService.lockMasterOrder(masterOrderId);
        RefundRequest refund = refundRequestRepository.findById(refundId).orElseThrow();
        LocalDateTime now = LocalDateTime.now();
        if (refund.getStatus() != RefundRequestStatus.APPROVED || refund.getProcessingSince() == null
                || (refund.getAskedAgainAt() != null && refund.getAskedAgainAt().isAfter(now.minus(ASK_AGAIN_AFTER)))) {
            return null; // answered, or another backend is asking right now
        }
        if (refund.getProcessingSince().isBefore(now.minus(KEY_IS_SAFE_FOR))) {
            refund.setProcessingSince(null); // reported once, then left alone
            refundRequestRepository.save(refund);
            log.error("[Refund] Request {} (order {}) has had no clear answer for 23 h, no longer retried - "
                    + "look up {} at the provider and settle it by hand", refundId, masterOrderId, "refund-" + refundId + "-" + refund.getAttempt());
            return null;
        }
        refund.setAskedAgainAt(now);
        refundRequestRepository.save(refund);
        return Instruction.of(refund, paymentRecords.findByOrderId(masterOrderId).orElseThrow());
    }
}
