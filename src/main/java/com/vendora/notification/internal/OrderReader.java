package com.vendora.notification.internal;

import com.vendora.order.IOrderService;
import com.vendora.order.domain.Order;
import com.vendora.refund.IRefundService;
import com.vendora.refund.domain.RefundRequest;
import com.vendora.shared.exception.BaseException;
import com.vendora.shared.exception.MessageType;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Optional;
import java.util.function.Function;

/** Reads an order or a refund for a listener in a short transaction of its own, over before anything is sent. */
@Component
class OrderReader {

    private final IOrderService orderService;
    private final IRefundService refundService;
    private final TransactionTemplate transaction;

    OrderReader(IOrderService orderService, IRefundService refundService, PlatformTransactionManager txManager) {
        this.orderService = orderService;
        this.refundService = refundService;
        this.transaction = new TransactionTemplate(txManager);
        this.transaction.setReadOnly(true);
    }

    /**
     * @param mapper runs inside the transaction; must return plain values, never entities
     * @return empty when the order is gone (its user was deleted): nobody to tell, nothing to retry
     */
    <T> Optional<T> read(Long orderId, Function<Order, T> mapper) {
        try {
            return Optional.ofNullable(transaction.execute(status -> mapper.apply(orderService.findEntityOrderById(orderId))));
        } catch (BaseException e) {
            if (e.getMessageType() == MessageType.ORDER_NOT_FOUND) {
                return Optional.empty();
            }
            throw e;
        }
    }

    /** Same rules as {@link #read}. */
    <T> Optional<T> readRefund(Long refundId, Function<RefundRequest, T> mapper) {
        return transaction.execute(status -> refundService.findEntityById(refundId).map(mapper));
    }
}
