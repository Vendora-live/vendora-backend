package com.vendora.integration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What LiveUpdates.keepListening relies on: a container that failed to start works after stop + start. */
class LiveUpdatesRedisIntegrationTest extends BaseIntegrationTest {

    @Autowired LettuceConnectionFactory appFactory;
    @Autowired StringRedisTemplate redis;

    /** Its own connection, not a spy on the application's: background jobs use that one while the test stubs it. */
    private static class SwitchableFactory extends LettuceConnectionFactory {
        private boolean down;

        SwitchableFactory(RedisStandaloneConfiguration configuration) {
            super(configuration);
        }

        @Override
        public RedisConnection getConnection() {
            if (down) {
                throw new RedisConnectionFailureException("down");
            }
            return super.getConnection();
        }
    }

    @Test
    void listeningStartsOnceRedisIsBack() throws Exception {
        CountDownLatch heard = new CountDownLatch(1);
        String channel = "test-" + uid();
        SwitchableFactory factory = new SwitchableFactory(appFactory.getStandaloneConfiguration());
        factory.afterPropertiesSet();
        factory.start();
        RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(factory);
        container.addMessageListener((message, pattern) -> heard.countDown(), new ChannelTopic(channel));
        container.afterPropertiesSet();
        try {
            factory.down = true;
            assertThrows(RuntimeException.class, container::start);

            factory.down = false;
            container.stop();
            container.start();

            assertTrue(container.isListening());
            redis.convertAndSend(channel, "x");
            assertTrue(heard.await(5, TimeUnit.SECONDS));
        } finally {
            container.destroy();
            factory.destroy();
        }
    }
}
