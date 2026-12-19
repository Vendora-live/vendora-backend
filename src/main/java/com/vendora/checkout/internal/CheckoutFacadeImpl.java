package com.vendora.checkout.internal;

import com.stripe.exception.StripeException;
import com.vendora.checkout.CheckoutFacade;
import com.vendora.notification.IEmailService;
import com.vendora.order.IOrderService;
import com.vendora.order.domain.Order;
import com.vendora.order.domain.OrderStatus;
import com.vendora.order.dto.DtoOrder;
import com.vendora.order.dto.DtoOrderRequest;
import com.vendora.payment.PaidInfo;
import com.vendora.payment.PaymentCompletion;
import com.vendora.payment.PaymentReconciler;
import com.vendora.payment.PaymentRecords;
import com.vendora.payment.domain.Payment;
import com.vendora.shared.exception.BaseException;
import com.vendora.shared.exception.ErrorMessage;
import com.vendora.shared.exception.MessageType;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Cancel and expiry are deliberately not one big transaction: asking the payment provider can end
 * in {@code PaymentReconciler.markPaid}, which opens its own transaction and would wait forever
 * for the order lock its own caller holds. So: ask the provider with nothing locked, then lock
 * the order, re-check its status and cancel.
 */
@Service
@Slf4j
class CheckoutFacadeImpl implements CheckoutFacade {

    private final IOrderService orderService;
    private final PaymentRecords paymentRecords;
    private final PaymentReconciler paymentReconciler;
    private final IEmailService emailService;
    private final PaymentCompletion paymentCompletion;
    private final TransactionTemplate transaction;

    CheckoutFacadeImpl(IOrderService orderService, PaymentRecords paymentRecords,
                       PaymentReconciler paymentReconciler, IEmailService emailService,
                       PaymentCompletion paymentCompletion, PlatformTransactionManager txManager) {
        this.orderService = orderService;
        this.paymentRecords = paymentRecords;
        this.paymentReconciler = paymentReconciler;
        this.emailService = emailService;
        this.paymentCompletion = paymentCompletion;
        this.transaction = new TransactionTemplate(txManager);
    }

    @Override
    public DtoOrder placeOrder(Long userId, DtoOrderRequest request) {
        return orderService.createOrder(userId, request);
    }

    @Override
    public void completePayment(Long masterOrderId, PaidInfo paid) {
        paymentCompletion.completePayment(masterOrderId, paid);
    }

    @Override
    public void cancelByBuyer(Long masterOrderId, Long userId) {
        Order order = orderService.findEntityOrderById(masterOrderId);
        if (order.getParentOrder() != null) { // buyers see sub-order ids, but only the master order is cancelled
            throw new BaseException(new ErrorMessage(MessageType.ORDER_NOT_FOUND, masterOrderId.toString()));
        }
        if (!order.getUser().getId().equals(userId)) {
            throw new BaseException(new ErrorMessage(MessageType.UNAUTHORIZED, "You can not cancel this order."));
        }
        if (order.getStatus() != OrderStatus.PENDING) {
            throw new BaseException(new ErrorMessage(MessageType.ORDER_CANNOT_BE_CANCELLED, order.getStatus().name()));
        }

        // Ask the provider first: a lost webhook leaves a charged order PENDING here (it gets marked
        // PAID instead), and an open payment is closed so it can't be paid after cancelling.
        boolean unpaid;
        try {
            unpaid = providerSaysUnpaid(masterOrderId);
        } catch (StripeException e) {
            throw new BaseException(new ErrorMessage(MessageType.ORDER_CANNOT_BE_CANCELLED, "payment check failed, try again"));
        }
        if (!unpaid) {
            throw new BaseException(new ErrorMessage(MessageType.ORDER_CANNOT_BE_CANCELLED, "payment already received"));
        }

        // Plain values for the @Async mail, read inside the transaction.
        String[] buyer = transaction.execute(status -> {
            Order locked = orderService.lockMasterOrder(masterOrderId);
            if (locked.getStatus() != OrderStatus.PENDING) {
                throw new BaseException(new ErrorMessage(MessageType.ORDER_CANNOT_BE_CANCELLED, locked.getStatus().name()));
            }
            cancelLocked(locked);
            return new String[]{locked.getUser().getEmail(), locked.getUser().getPreferredLanguage()};
        });
        emailService.sendOrderCancellationEmail(buyer[0], masterOrderId.toString(), "Your own choice", buyer[1]);
    }

    @Override
    public boolean expireIfUnpaid(Long masterOrderId) {
        try {
            if (!providerSaysUnpaid(masterOrderId)) {
                return false;
            }
        } catch (StripeException e) {
            log.warn("[Checkout] Could not ask the payment provider about order {}: {}", masterOrderId, e.getMessage());
            return false;
        }
        return Boolean.TRUE.equals(transaction.execute(status -> {
            Order locked = orderService.lockMasterOrder(masterOrderId);
            if (locked.getStatus() != OrderStatus.PENDING) {
                return false;
            }
            cancelLocked(locked);
            return true;
        }));
    }

    /** Nothing locked here: may mark the order paid in its own transaction. False = paid or in flight. */
    private boolean providerSaysUnpaid(Long masterOrderId) throws StripeException {
        Payment payment = paymentRecords.findByOrderId(masterOrderId).orElse(null);
        return payment == null || paymentReconciler.closeIfUnpaid(payment);
    }

    private void cancelLocked(Order locked) {
        orderService.cancelUnpaid(locked);
        paymentRecords.markFailed(locked.getId());
    }
}
