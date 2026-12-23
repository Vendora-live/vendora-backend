package com.vendora.notification.internal;

import com.vendora.notification.SseEmitterService;
import com.vendora.notification.dto.DtoSseNotification;
import com.vendora.order.OrderPaid;
import com.vendora.order.SubOrderStatusChanged;
import com.vendora.order.domain.OrderStatus;
import com.vendora.refund.IRefundService;
import com.vendora.refund.RefundDecided;
import com.vendora.refund.domain.RefundRequestStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;

/** Tells open web pages (SSE) what happened. Reworked in 5.6. The ids are stored in event_publication: never rename them. */
@Component
@RequiredArgsConstructor
class LiveUpdateListener {

    private final OrderReader orders;
    private final IRefundService refundService;
    private final SseEmitterService sse;

    @Async
    @TransactionalEventListener(id = "sse.new-order")
    void newOrder(OrderPaid event) {
        List<Long> sellerIds = orders.read(event.masterOrderId(), order -> order.getSubOrders().stream()
                .filter(sub -> sub.getStatus() != OrderStatus.CANCELLED)
                .filter(sub -> sub.getStore() != null && sub.getStore().getOwner() != null)
                .map(sub -> sub.getStore().getOwner().getId())
                .toList()).orElse(List.of());
        sellerIds.forEach(sellerId -> push(sellerId, "NEW_ORDER", "You have a new order!"));
    }

    @Async
    @TransactionalEventListener(id = "sse.order-status")
    void orderStatus(SubOrderStatusChanged event) {
        orders.read(event.subOrderId(), sub -> sub.getUser().getId())
                .ifPresent(buyerId -> push(buyerId, "ORDER_STATUS_UPDATED", "Your order status has been updated."));
    }

    @Async
    @TransactionalEventListener(id = "sse.refund")
    void refund(RefundDecided event) {
        boolean approved = event.result() == RefundRequestStatus.REFUNDED;
        refundService.findBuyerId(event.refundId()).ifPresent(buyerId -> push(buyerId,
                approved ? "REFUND_APPROVED" : "REFUND_REJECTED",
                approved ? "Your refund request has been approved." : "Your refund request has been rejected."));
    }

    private void push(Long userId, String type, String message) {
        sse.sendToUser(userId, type, new DtoSseNotification(type, message));
    }
}
