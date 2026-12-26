package com.vendora.shared.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

@Configuration
public class CORSConfig {

    @Value("${app.cors.allowed-origins}")
    private String allowedOrigins;

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();

        // Local development (web, emulator, LAN) plus APP_CORS_ALLOWED_ORIGINS.
        List<String> originPatterns = new ArrayList<>(List.of(
                "http://localhost:*",
                "http://127.0.0.1:*",
                "http://192.168.*.*",
                "http://10.0.2.2:*"
        ));
        Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .filter(origin -> !origin.isEmpty())
                .forEach(originPatterns::add);
        configuration.setAllowedOriginPatterns(originPatterns);

        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "PATCH", "OPTIONS"));
        configuration.setAllowCredentials(true);
        configuration.setAllowedHeaders(List.of("*"));

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        // iyzico sends the buyer's browser back with a form POST from its own site; first match wins.
        CorsConfiguration anySite = new CorsConfiguration();
        anySite.setAllowedOrigins(List.of("*"));
        anySite.setAllowedMethods(List.of("POST"));
        source.registerCorsConfiguration("/api/payments/iyzico/callback", anySite);
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
