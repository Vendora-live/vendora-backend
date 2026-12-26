package com.vendora.payment.internal;

import com.vendora.payment.PaymentRefunds;
import com.vendora.payment.RefundOutcome;
import com.vendora.payment.UnexpectedPaymentReceived;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Gives back money no order is waiting for. The outbox repeats it until the provider answers; the key is built
 * from the charge, so repeats and doubled webhooks refund once. The listener id is stored: never rename it.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class UnexpectedPaymentRefunder {

    private final PaymentRefunds refunds;

    @Async
    @TransactionalEventListener(id = "payment.refund-unexpected")
    void refund(UnexpectedPaymentReceived event) {
        RefundOutcome outcome = refunds.refund(event.provider(), event.chargeRef(), event.amount(),
                "unexpected-" + event.chargeRef());
        switch (outcome.result()) {
            case SUCCEEDED -> log.error("[Payment] Order {} was charged although cancelled or already paid; {} {} was refunded automatically",
                    event.masterOrderId(), event.provider(), event.chargeRef());
            case REJECTED -> log.error("[Payment] Order {}: automatic refund of {} {} was refused ({}), refund it by hand",
                    event.masterOrderId(), event.provider(), event.chargeRef(), outcome.reason());
            case UNKNOWN -> throw new IllegalStateException("Automatic refund of " + event.chargeRef()
                    + " has no clear answer yet: " + outcome.reason());
        }
    }
}
