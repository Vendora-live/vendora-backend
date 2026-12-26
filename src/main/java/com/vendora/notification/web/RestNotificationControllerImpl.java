package com.vendora.notification.web;

import com.vendora.notification.INotificationService;
import com.vendora.notification.SseEmitterService;
import com.vendora.notification.dto.DtoNotification;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;
import com.vendora.shared.web.RestBaseController;
import com.vendora.shared.utils.RootEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;

@RestController
@RequiredArgsConstructor
public class RestNotificationControllerImpl extends RestBaseController implements IRestNotificationController {

    private final INotificationService notificationService;
    private final SseEmitterService sseEmitterService;

    @Override
    public RootEntity<RestPageableEntity<DtoNotification>> findMine(UserDetails userDetails, RestPageableRequest request) {
        return ok(notificationService.findMine(getUserIdByToken(userDetails), request));
    }

    @Override
    public RootEntity<Long> countUnread(UserDetails userDetails) {
        return ok(notificationService.countUnread(getUserIdByToken(userDetails)));
    }

    @Override
    public RootEntity<Void> markRead(UserDetails userDetails, Long id) {
        notificationService.markRead(getUserIdByToken(userDetails), id);
        return ok();
    }

    @Override
    public RootEntity<Void> markAllRead(UserDetails userDetails) {
        notificationService.markAllRead(getUserIdByToken(userDetails));
        return ok();
    }

    @Override
    public SseEmitter stream(UserDetails userDetails) {
        return sseEmitterService.createEmitter(getUserIdByToken(userDetails));
    }

    /** A live connection whose tab was closed. Nobody is left to answer, and without this Tomcat logs it as an error. */
    @ExceptionHandler(IOException.class)
    void clientIsGone() {
    }
}
