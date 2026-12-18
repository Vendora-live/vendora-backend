package com.vendora.checkout.internal;

import com.vendora.order.IOrderService;
import com.vendora.order.domain.Order;
import com.vendora.order.domain.OrderStatus;
import com.vendora.payment.PaidInfo;
import com.vendora.payment.PaymentCompletion;
import com.vendora.payment.PaymentRecords;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Separate from {@link CheckoutFacadeImpl} on purpose: the facade uses PaymentReconciler, the
 * reconciler uses PaymentCompletion, so the facade itself cannot be that PaymentCompletion
 * without a bean cycle.
 */
@Component
@RequiredArgsConstructor
@Slf4j
class PaymentCompletionImpl implements PaymentCompletion {

    private final IOrderService orderService;
    private final PaymentRecords paymentRecords;

    @Override
    @Transactional
    public void completePayment(Long masterOrderId, PaidInfo paid) {
        Order master = orderService.lockMasterOrder(masterOrderId);
        if (master.getStatus() != OrderStatus.PENDING) {
            if (master.getStatus() == OrderStatus.CANCELLED) {
                log.error("[Checkout] Order {} was charged but is already CANCELLED - needs manual refund (Phase 5.9)",
                        masterOrderId);
            }
            return; // PAID (or later): the same payment arrived twice
        }
        paymentRecords.markSucceeded(masterOrderId, paid.transactionKey(), paid.paymentIntentId());
        orderService.markPaid(master);
    }
}
