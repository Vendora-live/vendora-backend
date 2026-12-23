package com.vendora.catalog.internal;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.services.s3.S3Client;

import java.time.Duration;

@Configuration
@ConditionalOnProperty(name = "app.storage.type", havingValue = "s3")
class S3Config {

    /** Region (AWS_REGION) and credentials (the machine's role) come from the SDK's default chain, never from our settings. */
    @Bean
    S3Client s3Client() {
        return S3Client.builder()
                .httpClientBuilder(UrlConnectionHttpClient.builder()
                        .connectionTimeout(Duration.ofSeconds(3))
                        .socketTimeout(Duration.ofSeconds(10)))
                .build();
    }
}
