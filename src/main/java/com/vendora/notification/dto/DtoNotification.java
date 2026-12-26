package com.vendora.notification.dto;

import com.vendora.notification.domain.Notification;
import com.vendora.notification.domain.NotificationType;

import java.time.Instant;
import java.util.Map;

/** One line of the bell; the live message is exactly the same. */
public record DtoNotification(Long id, NotificationType type, Long orderId, Long refundId, Long productId,
                              Map<String, Object> data, Instant createdAt, Instant readAt) {

    public static DtoNotification of(Notification n) {
        return new DtoNotification(n.getId(), n.getType(), n.getOrderId(), n.getRefundId(), n.getProductId(),
                n.getData(), n.getCreatedAt(), n.getReadAt());
    }
}
