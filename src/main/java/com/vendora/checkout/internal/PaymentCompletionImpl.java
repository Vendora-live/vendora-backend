package com.vendora.checkout.internal;

import com.vendora.order.IOrderService;
import com.vendora.order.domain.Order;
import com.vendora.order.domain.OrderStatus;
import com.vendora.payment.PaidInfo;
import com.vendora.payment.PaymentCompletion;
import com.vendora.payment.PaymentRecords;
import com.vendora.payment.UnexpectedPaymentReceived;
import com.vendora.payment.domain.Payment;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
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

    private static final String CURRENCY = "TRY";

    private final IOrderService orderService;
    private final PaymentRecords paymentRecords;
    private final ApplicationEventPublisher events;

    @Override
    @Transactional
    public void completePayment(Long masterOrderId, PaidInfo paid) {
        Order master = orderService.lockMasterOrder(masterOrderId);
        if (master.getStatus() != OrderStatus.PENDING) {
            handleLatePayment(master, paid);
            return;
        }
        if (!isExactPrice(master, paid)) {
            log.error("[Checkout] Order {} costs {} {} but the provider reports {} {} for {} - not marked paid, check it by hand",
                    masterOrderId, master.getGrandTotal(), CURRENCY, paid.amount(), paid.currency(), paid.paymentIntentId());
            return;
        }
        paymentRecords.markSucceeded(masterOrderId, paid);
        orderService.markPaid(master);
    }

    /** The same payment reported twice changes nothing; any other money goes back to the buyer. */
    private void handleLatePayment(Order master, PaidInfo paid) {
        String acceptedCharge = paymentRecords.findCurrent(master.getId()).map(Payment::getPaymentIntentId).orElse(null);
        if (paid.paymentIntentId() == null || paid.paymentIntentId().equals(acceptedCharge)) {
            return;
        }
        if (acceptedCharge == null && master.getStatus() != OrderStatus.CANCELLED) {
            log.error("[Checkout] Order {} is {} without a stored charge, but {} was paid for it - check it by hand",
                    master.getId(), master.getStatus(), paid.paymentIntentId());
            return;
        }
        events.publishEvent(UnexpectedPaymentReceived.of(master.getId(), paid));
    }

    private static boolean isExactPrice(Order master, PaidInfo paid) {
        return paid.amount() != null && master.getGrandTotal().compareTo(paid.amount()) == 0
                && CURRENCY.equals(paid.currency());
    }
}
