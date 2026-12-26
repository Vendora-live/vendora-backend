package com.vendora.notification.internal;

import com.vendora.catalog.IWishlistService;
import com.vendora.catalog.ProductPriceDropped;
import com.vendora.notification.domain.NotificationType;
import com.vendora.order.OrderPaid;
import com.vendora.order.SubOrderStatusChanged;
import com.vendora.order.domain.OrderStatus;
import com.vendora.payment.ExtraPaymentRefunded;
import com.vendora.refund.IRefundService;
import com.vendora.refund.RefundDecided;
import com.vendora.refund.domain.RefundRequestStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Decides who gets which entry in the bell. The ids are stored in event_publication: never rename them. */
@Component
@RequiredArgsConstructor
class NotificationListener {

    private static final Duration PRICE_DROP_PAUSE = Duration.ofDays(7);

    private final OrderReader orders;
    private final IRefundService refundService;
    private final IWishlistService wishlistService;
    private final NotificationRepository notifications;
    private final NotificationSender sender;

    private record SellerOrder(Long sellerId, Long subOrderId) {}

    @Async
    @TransactionalEventListener(id = "sse.new-order")
    void newOrder(OrderPaid event) {
        List<SellerOrder> sold = orders.read(event.masterOrderId(), order -> order.getSubOrders().stream()
                .filter(sub -> sub.getStatus() != OrderStatus.CANCELLED)
                .filter(sub -> sub.getStore() != null && sub.getStore().getOwner() != null)
                .map(sub -> new SellerOrder(sub.getStore().getOwner().getId(), sub.getId()))
                .toList()).orElse(List.of());
        sold.forEach(s -> sender.aboutOrder(event, s.sellerId(), NotificationType.NEW_ORDER, s.subOrderId(), null));
    }

    @Async
    @TransactionalEventListener(id = "sse.order-status")
    void orderStatus(SubOrderStatusChanged event) {
        NotificationType type = switch (event.to()) {
            case SHIPPED -> NotificationType.ORDER_SHIPPED;
            case DELIVERED -> NotificationType.ORDER_DELIVERED;
            default -> null; // a corrected shipment is no news for the buyer
        };
        if (type != null) {
            orders.read(event.masterOrderId(), order -> order.getUser().getId())
                    .ifPresent(buyerId -> sender.aboutOrder(event, buyerId, type, event.masterOrderId(), null));
        }
    }

    @Async
    @TransactionalEventListener(id = "sse.refund")
    void refund(RefundDecided event) {
        NotificationType type = event.result() == RefundRequestStatus.REFUNDED
                ? NotificationType.REFUND_APPROVED : NotificationType.REFUND_REJECTED;
        refundService.findBuyerId(event.refundId()).ifPresent(buyerId -> sender.aboutRefund(event, buyerId, type,
                event.refundId(), refundService.findMasterOrderId(event.refundId()).orElse(null)));
    }

    @Async
    @TransactionalEventListener(id = "notification.extra-payment")
    void extraPayment(ExtraPaymentRefunded event) {
        orders.read(event.masterOrderId(), order -> order.getUser().getId())
                .ifPresent(buyerId -> sender.aboutOrder(event, buyerId, NotificationType.EXTRA_PAYMENT_REFUNDED,
                        event.masterOrderId(), Map.of("amount", event.amount())));
    }

    @Async
    @TransactionalEventListener(id = "notification.price-drop")
    void priceDropped(ProductPriceDropped event) {
        Map<String, Object> data = new HashMap<>(); // imageUrl may be null
        data.put("productName", event.productName());
        data.put("imageUrl", event.imageUrl());
        data.put("oldPrice", event.oldPrice());
        data.put("newPrice", event.newPrice());

        Set<Long> toldLately = notifications.findUserIdsToldAboutPriceSince(event.productId(), Instant.now().minus(PRICE_DROP_PAUSE));
        wishlistService.findUserIdsByProductId(event.productId()).stream()
                .filter(userId -> !toldLately.contains(userId))
                .forEach(userId -> sender.aboutProduct(event, userId, NotificationType.FAVORITE_PRICE_DROPPED,
                        event.productId(), data));
    }
}
