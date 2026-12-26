package com.vendora.notification.internal;

import com.vendora.notification.INotificationService;
import com.vendora.notification.domain.Notification;
import com.vendora.notification.dto.DtoNotification;
import com.vendora.shared.utils.PagerUtil;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.Map;

@Service
@RequiredArgsConstructor
class NotificationServiceImpl implements INotificationService {

    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 50;

    private final NotificationRepository notifications;
    private final LiveUpdates live;
    private final PlatformTransactionManager txManager;

    @Override
    public RestPageableEntity<DtoNotification> findMine(Long userId, RestPageableRequest request) {
        int size = request.getPageSize() < 1 ? DEFAULT_PAGE_SIZE : Math.min(request.getPageSize(), MAX_PAGE_SIZE);
        Page<Notification> page = notifications.findByUserIdOrderByIdDesc(userId,
                PageRequest.of(Math.max(request.getPageNumber(), 0), size));
        return PagerUtil.toPageableResponse(page, page.getContent().stream().map(DtoNotification::of).toList());
    }

    @Override
    public long countUnread(Long userId) {
        return notifications.countByUserIdAndReadAtIsNull(userId);
    }

    @Override
    public void markRead(Long userId, Long notificationId) {
        Integer changed = new TransactionTemplate(txManager).execute(
                status -> notifications.markRead(notificationId, userId, Instant.now()));
        tellOtherScreens(userId, changed);
    }

    @Override
    public void markAllRead(Long userId) {
        Integer changed = new TransactionTemplate(txManager).execute(
                status -> notifications.markAllRead(userId, Instant.now()));
        tellOtherScreens(userId, changed);
    }

    /** After the commit, so a screen that asks again sees the new state. */
    private void tellOtherScreens(Long userId, Integer changed) {
        if (changed != null && changed > 0) {
            live.send(userId, "notifications-read", Map.of());
        }
    }
}
