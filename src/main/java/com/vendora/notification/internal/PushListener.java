package com.vendora.notification.internal;

import com.vendora.notification.domain.Notification;
import com.vendora.notification.domain.PushDevice;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.io.IOException;

/** Rings one phone. A failure leaves the event open, and EventRetryJob hands it over again for 24 h. */
@Component
@RequiredArgsConstructor
@ConditionalOnExpression("!'${firebase.credentials:}'.isBlank()")
class PushListener {

    private final NotificationRepository notifications;
    private final PushDeviceRepository devices;
    private final FcmClient firebase;

    @Async
    @TransactionalEventListener(id = "push.phone")
    void push(PushNeeded event) throws IOException, InterruptedException {
        Notification entry = notifications.findById(event.notificationId()).orElse(null);
        PushDevice phone = devices.findById(event.deviceId()).orElse(null);
        // Signed out, handed on to someone else, or read on another screen while a retry was waiting.
        if (entry == null || phone == null || !phone.getUserId().equals(entry.getUserId()) || entry.getReadAt() != null) {
            return;
        }
        if (!firebase.send(phone.getInstallationId(), entry, PushText.of(entry, phone.getLanguage()))) {
            devices.unregister(phone.getUserId(), phone.getInstallationId());
        }
    }
}
