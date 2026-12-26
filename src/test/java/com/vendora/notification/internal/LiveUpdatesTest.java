package com.vendora.notification.internal;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vendora.notification.SseEmitterService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.connection.DefaultMessage;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class LiveUpdatesTest {

    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    private final SseEmitterService connections = mock(SseEmitterService.class);
    private final LettuceConnectionFactory nowhere = new LettuceConnectionFactory("localhost", 1);
    private final LiveUpdates live = new LiveUpdates(redis, connections, new ObjectMapper(), nowhere);

    @AfterEach
    void stop() throws Exception {
        live.destroy();
        nowhere.destroy();
    }

    @Test
    void redisDeliversSoNothingIsSentTwice() {
        when(redis.convertAndSend(anyString(), any())).thenReturn(1L);

        live.send(7L, "notification", Map.of("id", 1));

        verify(redis).convertAndSend(eq(LiveUpdates.CHANNEL), contains("\"userId\":7"));
        verify(connections, never()).sendToUser(any(), any(), any());
    }

    @Test
    void redisDownStillReachesTheUsersOfThisInstance() {
        when(redis.convertAndSend(anyString(), any())).thenThrow(new RedisConnectionFailureException("down"));

        live.send(7L, "notification", Map.of("id", 1));

        verify(connections).sendToUser(7L, "notification", "{\"id\":1}");
    }

    @Test
    void nobodyListeningOnRedisStillReachesTheUsersOfThisInstance() {
        when(redis.convertAndSend(anyString(), any())).thenReturn(0L);

        live.send(7L, "notification", Map.of("id", 1));

        verify(connections).sendToUser(7L, "notification", "{\"id\":1}");
    }

    @Test
    void aMessageFromAnotherInstanceGoesToTheUsersOfThisOne() {
        live.onMessage(new DefaultMessage(LiveUpdates.CHANNEL.getBytes(StandardCharsets.UTF_8),
                "{\"userId\":7,\"event\":\"notification\",\"data\":\"{\\\"id\\\":1}\"}".getBytes(StandardCharsets.UTF_8)), null);

        verify(connections).sendToUser(7L, "notification", "{\"id\":1}");
    }

    @Test
    void missingRedisNeverStopsTheApplication() {
        nowhere.afterPropertiesSet();
        nowhere.start();

        assertDoesNotThrow(live::keepListening);
        assertDoesNotThrow(live::keepListening);
    }
}
