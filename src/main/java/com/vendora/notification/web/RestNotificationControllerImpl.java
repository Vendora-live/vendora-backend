package com.vendora.notification.web;

import com.vendora.account.domain.User;
import com.vendora.notification.SseEmitterService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequiredArgsConstructor
public class RestNotificationControllerImpl implements IRestNotificationController {

    private final SseEmitterService sseEmitterService;

    @Override
    public SseEmitter stream(@AuthenticationPrincipal UserDetails userDetails) {
        Long userId = ((User) userDetails).getId();
        return sseEmitterService.createEmitter(userId);
    }
}
