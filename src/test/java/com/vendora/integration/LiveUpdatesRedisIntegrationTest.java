package com.vendora.integration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.doThrow;

/** What LiveUpdates.keepListening relies on: a container that failed to start works after stop + start. */
class LiveUpdatesRedisIntegrationTest extends BaseIntegrationTest {

    @SpyBean LettuceConnectionFactory factory;
    @Autowired org.springframework.data.redis.core.StringRedisTemplate redis;

    @Test
    void listeningStartsOnceRedisIsBack() throws Exception {
        CountDownLatch heard = new CountDownLatch(1);
        String channel = "test-" + uid();
        RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(factory);
        container.addMessageListener((message, pattern) -> heard.countDown(), new ChannelTopic(channel));
        container.afterPropertiesSet();
        try {
            doThrow(new RedisConnectionFailureException("down")).when(factory).getConnection();
            assertThrows(RuntimeException.class, container::start);

            doCallRealMethod().when(factory).getConnection();
            container.stop();
            container.start();

            assertTrue(container.isListening());
            redis.convertAndSend(channel, "x");
            assertTrue(heard.await(5, TimeUnit.SECONDS));
        } finally {
            container.destroy();
        }
    }
}
