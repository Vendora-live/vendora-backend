package com.vendora.shared.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.cors.CorsConfiguration;

import static org.assertj.core.api.Assertions.assertThat;

class CORSConfigTest {

    private static CorsConfiguration corsFor(String allowedOrigins) {
        CORSConfig config = new CORSConfig();
        ReflectionTestUtils.setField(config, "allowedOrigins", allowedOrigins);
        return config.corsConfigurationSource()
                .getCorsConfiguration(new MockHttpServletRequest("GET", "/api/products"));
    }

    @Test
    void configuredOriginsAreAllowed() {
        CorsConfiguration cors = corsFor("https://vendora.live, https://www.vendora.live");

        assertThat(cors.checkOrigin("https://vendora.live")).isEqualTo("https://vendora.live");
        assertThat(cors.checkOrigin("https://www.vendora.live")).isEqualTo("https://www.vendora.live");
    }

    @Test
    void otherOriginsAreRejected() {
        CorsConfiguration cors = corsFor("https://vendora.live");

        assertThat(cors.checkOrigin("https://evil.example")).isNull();
        assertThat(cors.checkOrigin("https://vendora.live.evil.example")).isNull();
        assertThat(cors.checkOrigin("http://vendora.live")).isNull();
    }

    @Test
    void localDevelopmentStillWorks() {
        CorsConfiguration cors = corsFor("https://vendora.live");

        assertThat(cors.checkOrigin("http://localhost:4200")).isEqualTo("http://localhost:4200");
        assertThat(cors.checkOrigin("http://10.0.2.2:8080")).isEqualTo("http://10.0.2.2:8080");
    }
}
