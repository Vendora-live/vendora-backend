package com.vendora.notification.internal;

import com.vendora.notification.domain.Notification;
import com.vendora.notification.domain.NotificationType;
import com.vendora.notification.dto.DtoNotification;
import com.vendora.shared.DomainEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;

/** Puts an entry into a user's bell, then shows it on the screens the user has open. */
@Component
@RequiredArgsConstructor
public class NotificationSender {

    private static final Duration KEEP = Duration.ofDays(90);

    private final NotificationRepository notifications;
    private final LiveUpdates live;

    void aboutOrder(DomainEvent event, Long userId, NotificationType type, Long orderId, Map<String, Object> data) {
        Notification entry = entry(event, userId, type, orderId);
        entry.setOrderId(orderId);
        entry.setData(data);
        send(entry);
    }

    void aboutRefund(DomainEvent event, Long userId, NotificationType type, Long refundId, Long orderId) {
        Notification entry = entry(event, userId, type, orderId);
        entry.setOrderId(orderId);
        entry.setRefundId(refundId);
        send(entry);
    }

    void aboutProduct(DomainEvent event, Long userId, NotificationType type, Long productId, Map<String, Object> data) {
        Notification entry = entry(event, userId, type, null);
        entry.setProductId(productId);
        entry.setData(data);
        send(entry);
    }

    /** The order is in the key because one paid order can hold two stores of the same seller. */
    private static Notification entry(DomainEvent event, Long userId, NotificationType type, Long orderId) {
        Notification entry = new Notification();
        entry.setEventKey(event.eventId() + ":" + userId + ":" + (orderId == null ? "" : orderId));
        entry.setUserId(userId);
        entry.setType(type);
        return entry;
    }

    private void send(Notification entry) {
        if (notifications.existsByEventKey(entry.getEventKey())) {
            return; // the outbox handed the event over again
        }
        live.send(entry.getUserId(), "notification", DtoNotification.of(notifications.save(entry)));
    }

    @Scheduled(cron = "0 0 3 * * *")
    @Transactional
    public void deleteOld() {
        notifications.deleteOlderThan(Instant.now().minus(KEEP));
    }
}
