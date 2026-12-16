package com.vendora.notification;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vendora.notification.dto.DtoSseNotification;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Service
@RequiredArgsConstructor
public class SseEmitterService {

    private final ObjectMapper objectMapper;
    private final Map<Long, SseEmitter> emitters = new ConcurrentHashMap<>();

    public SseEmitter createEmitter(Long userId) {
        SseEmitter existing = emitters.remove(userId);
        if (existing != null) {
            existing.complete();
        }

        SseEmitter emitter = new SseEmitter(Long.MAX_VALUE);
        emitters.put(userId, emitter);
        emitter.onCompletion(() -> emitters.remove(userId));
        emitter.onTimeout(() -> { emitters.remove(userId); emitter.complete(); });
        emitter.onError(e -> emitters.remove(userId));
        return emitter;
    }

    public void sendToUser(Long userId, String eventName, DtoSseNotification notification) {
        SseEmitter emitter = emitters.get(userId);
        if (emitter == null) return;
        try {
            emitter.send(SseEmitter.event().name(eventName).data(objectMapper.writeValueAsString(notification)));
        } catch (IOException e) {
            emitters.remove(userId);
            log.debug("SSE emitter removed for userId={}: {}", userId, e.getMessage());
        }
    }
}
