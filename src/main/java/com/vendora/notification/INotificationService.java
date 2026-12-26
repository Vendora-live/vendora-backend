package com.vendora.notification;

import com.vendora.notification.dto.DtoNotification;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;

/** The user's own bell; someone else's id changes nothing. */
public interface INotificationService {

    /** Newest first. */
    RestPageableEntity<DtoNotification> findMine(Long userId, RestPageableRequest request);

    long countUnread(Long userId);

    void markRead(Long userId, Long notificationId);

    void markAllRead(Long userId);
}
