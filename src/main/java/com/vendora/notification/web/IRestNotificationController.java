package com.vendora.notification.web;

import com.vendora.notification.dto.DtoNotification;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;
import com.vendora.shared.utils.RootEntity;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/** Every signed-in user, always their own notifications. */
@RequestMapping("/api/notifications")
public interface IRestNotificationController {

    @GetMapping
    RootEntity<RestPageableEntity<DtoNotification>> findMine(@AuthenticationPrincipal UserDetails userDetails,
                                                             @ModelAttribute RestPageableRequest request);

    @GetMapping("/unread-count")
    RootEntity<Long> countUnread(@AuthenticationPrincipal UserDetails userDetails);

    @PutMapping("/{id}/read")
    RootEntity<Void> markRead(@AuthenticationPrincipal UserDetails userDetails, @PathVariable Long id);

    @PutMapping("/read-all")
    RootEntity<Void> markAllRead(@AuthenticationPrincipal UserDetails userDetails);

    /** Events: "notification" (a DtoNotification) and "notifications-read" (another screen read some; ask again). */
    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    SseEmitter stream(@AuthenticationPrincipal UserDetails userDetails);
}
