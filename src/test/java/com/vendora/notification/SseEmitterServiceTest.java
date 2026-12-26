package com.vendora.notification;

import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SseEmitterServiceTest {

    private final SseEmitterService connections = new SseEmitterService();

    private static void assertClosed(SseEmitter emitter) {
        assertThrows(IllegalStateException.class, () -> emitter.send("x"));
    }

    private static void assertOpen(SseEmitter emitter) {
        assertDoesNotThrow(() -> emitter.send("x"));
    }

    @Test
    void secondTabKeepsTheFirstOneOpen() {
        SseEmitter first = connections.createEmitter(1L);
        SseEmitter second = connections.createEmitter(1L);

        assertOpen(first);
        assertOpen(second);
    }

    @Test
    void eleventhTabClosesOnlyTheOldestOfThatUser() {
        SseEmitter other = connections.createEmitter(2L);
        SseEmitter oldest = connections.createEmitter(1L);
        SseEmitter next = connections.createEmitter(1L);
        for (int i = 0; i < 9; i++) {
            connections.createEmitter(1L);
        }

        assertClosed(oldest);
        assertOpen(next);
        assertOpen(other);
    }

    @Test
    void shutdownClosesEveryConnection() {
        SseEmitter first = connections.createEmitter(1L);
        SseEmitter second = connections.createEmitter(2L);

        connections.closeAll();

        assertClosed(first);
        assertClosed(second);
    }

    @Test
    void sendingToAClosedTabHurtsNobody() {
        connections.createEmitter(1L).complete();
        SseEmitter open = connections.createEmitter(1L);

        assertDoesNotThrow(() -> connections.sendToUser(1L, "notification", "{}"));
        assertDoesNotThrow(connections::keepAlive);
        assertDoesNotThrow(() -> connections.sendToUser(99L, "notification", "{}"));
        assertOpen(open);
    }
}
