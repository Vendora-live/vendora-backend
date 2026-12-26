package com.vendora.payment.internal;

import com.vendora.payment.ExtraPaymentRefunded;
import com.vendora.payment.PaymentRefunds;
import com.vendora.payment.RefundOutcome;
import com.vendora.payment.UnexpectedPaymentReceived;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Gives back money no order is waiting for. The outbox repeats it until the provider answers; the key is built
 * from the charge, so repeats and doubled webhooks refund once. The listener id is stored: never rename it.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class UnexpectedPaymentRefunder {

    private final PaymentRefunds refunds;
    private final ApplicationEventPublisher events;
    private final PlatformTransactionManager txManager;

    @Async
    @TransactionalEventListener(id = "payment.refund-unexpected")
    void refund(UnexpectedPaymentReceived event) {
        RefundOutcome outcome = refunds.refund(event.provider(), event.chargeRef(), event.amount(),
                "unexpected-" + event.chargeRef());
        switch (outcome.result()) {
            case SUCCEEDED -> {
                log.error("[Payment] Order {} was charged although cancelled or already paid; {} {} was refunded automatically",
                        event.masterOrderId(), event.provider(), event.chargeRef());
                // the outbox only takes events published inside a transaction
                new TransactionTemplate(txManager).executeWithoutResult(
                        status -> events.publishEvent(ExtraPaymentRefunded.of(event)));
            }
            case REJECTED -> log.error("[Payment] Order {}: automatic refund of {} {} was refused ({}), refund it by hand",
                    event.masterOrderId(), event.provider(), event.chargeRef(), outcome.reason());
            case UNKNOWN -> throw new IllegalStateException("Automatic refund of " + event.chargeRef()
                    + " has no clear answer yet: " + outcome.reason());
        }
    }
}
