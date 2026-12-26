package com.vendora.notification.internal;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.vendora.notification.SseEmitterService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * Reaches a user's open screens on whichever backend instance they are connected to: every message goes through
 * Redis and each instance passes it to its own connections. Never repeated; a client reads the API again
 * whenever it reconnects. Without Redis only this instance's users are reached.
 */
@Slf4j
@Component
class LiveUpdates implements MessageListener, DisposableBean {

    static final String CHANNEL = "live-updates";

    private final StringRedisTemplate redis;
    private final SseEmitterService connections;
    private final ObjectMapper json;
    private final RedisMessageListenerContainer container = new RedisMessageListenerContainer();

    LiveUpdates(StringRedisTemplate redis, SseEmitterService connections, ObjectMapper json, RedisConnectionFactory factory) {
        this.redis = redis;
        this.connections = connections;
        this.json = json;
        container.setConnectionFactory(factory);
        container.addMessageListener(this, new ChannelTopic(CHANNEL));
        container.afterPropertiesSet();
    }

    private record Envelope(Long userId, String event, String data) {}

    void send(Long userId, String event, Object payload) {
        Envelope envelope = new Envelope(userId, event, write(payload));
        if (!publish(envelope)) {
            connections.sendToUser(userId, event, envelope.data());
        }
    }

    /** False when nobody can have received it: Redis is down, or no instance listens yet. */
    private boolean publish(Envelope envelope) {
        try {
            Long receivers = redis.convertAndSend(CHANNEL, write(envelope));
            return receivers != null && receivers > 0;
        } catch (DataAccessException e) {
            log.warn("[Live] Redis is not available, only this instance's users are reached: {}", e.getMessage());
            return false;
        }
    }

    @Override
    public void onMessage(Message message, byte[] pattern) {
        try {
            Envelope envelope = json.readValue(message.getBody(), Envelope.class);
            connections.sendToUser(envelope.userId(), envelope.event(), envelope.data());
        } catch (IOException e) {
            log.error("[Live] Unreadable message on {}", CHANNEL, e);
        }
    }

    /** Started here and not by Spring: Redis is optional, and starting the container without it would end the application. */
    @Scheduled(fixedDelay = 10_000)
    void keepListening() {
        if (container.isListening()) {
            return;
        }
        try {
            container.stop(); // a failed start still counts as started
            container.start();
        } catch (RuntimeException e) {
            log.warn("[Live] Cannot listen on Redis yet: {}", e.getMessage());
        }
    }

    @Override
    public void destroy() throws Exception {
        container.destroy();
    }

    private String write(Object value) {
        try {
            return json.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }
}
