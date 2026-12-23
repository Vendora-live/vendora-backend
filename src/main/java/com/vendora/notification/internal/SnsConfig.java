package com.vendora.notification.internal;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.arns.Arn;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.sns.SnsClient;

import java.time.Duration;

@Configuration
@ConditionalOnProperty(name = "app.mail.transport", havingValue = "sns")
class SnsConfig {

    /** Region comes from the topic, credentials from the SDK's default chain. A missing or broken topic ARN stops the start. */
    @Bean
    SnsClient snsClient(@Value("${app.mail.sns-topic-arn}") String topicArn) {
        String region = Arn.fromString(topicArn).region().orElseThrow();
        return SnsClient.builder()
                .region(Region.of(region))
                .httpClientBuilder(UrlConnectionHttpClient.builder()
                        .connectionTimeout(Duration.ofSeconds(3))
                        .socketTimeout(Duration.ofSeconds(10)))
                .build();
    }
}
