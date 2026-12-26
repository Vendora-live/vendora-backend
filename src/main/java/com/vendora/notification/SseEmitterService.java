package com.vendora.notification;

import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

/** The open live connections of this instance. A user has one per tab or phone. */
@Service
public class SseEmitterService {

    private static final int MAX_PER_USER = 10;
    /** Clients reconnect by themselves; this only stops forgotten connections from staying forever. */
    private static final Duration LIFETIME = Duration.ofMinutes(30);

    /** Lists are never changed, only replaced. Oldest connection first. */
    private final Map<Long, List<SseEmitter>> emitters = new ConcurrentHashMap<>();

    public SseEmitter createEmitter(Long userId) {
        SseEmitter emitter = new SseEmitter(LIFETIME.toMillis());
        emitter.onCompletion(() -> remove(userId, emitter));
        emitter.onTimeout(emitter::complete);
        emitter.onError(e -> remove(userId, emitter));

        List<SseEmitter> open = emitters.merge(userId, List.of(emitter),
                (old, added) -> Stream.concat(old.stream(), added.stream()).toList());
        open.stream().limit(Math.max(0, open.size() - MAX_PER_USER)).forEach(oldest -> {
            remove(userId, oldest);
            oldest.complete();
        });
        send(userId, emitter, SseEmitter.event().comment("connected")); // the client knows at once that it is connected
        return emitter;
    }

    public void sendToUser(Long userId, String eventName, String json) {
        emitters.getOrDefault(userId, List.of())
                .forEach(emitter -> send(userId, emitter, SseEmitter.event().name(eventName).data(json)));
    }

    /** Keeps proxies from closing a quiet connection and finds the dead ones. Async: a slow client must not hold up other jobs. */
    @Async
    @Scheduled(fixedDelay = 25_000, initialDelay = 25_000)
    public void keepAlive() {
        emitters.forEach((userId, open) -> open.forEach(
                emitter -> send(userId, emitter, SseEmitter.event().comment("ping"))));
    }

    /** Before the web server stops: it would wait 30 s for connections that never end by themselves. */
    @EventListener(ContextClosedEvent.class)
    void closeAll() {
        emitters.values().forEach(open -> open.forEach(SseEmitter::complete));
    }

    private void send(Long userId, SseEmitter emitter, SseEmitter.SseEventBuilder event) {
        try {
            emitter.send(event);
        } catch (IOException | IllegalStateException e) {
            remove(userId, emitter); // the tab is gone
        }
    }

    private void remove(Long userId, SseEmitter emitter) {
        emitters.computeIfPresent(userId, (id, open) -> {
            List<SseEmitter> left = open.stream().filter(other -> other != emitter).toList();
            return left.isEmpty() ? null : left;
        });
    }
}
