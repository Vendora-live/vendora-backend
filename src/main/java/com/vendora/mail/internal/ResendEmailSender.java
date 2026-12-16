package com.vendora.mail.internal;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vendora.mail.EmailSender;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Default sender (no Spring profile set in prod): Resend HTTP API. */
@Slf4j
@Component
@Profile("!dev")
public class ResendEmailSender implements EmailSender {

    @Value("${app.mail.from}")
    private String fromEmail;

    @Value("${app.resend.api-key}")
    private String mailApiKey;

    private final RestTemplate restTemplate = new RestTemplate();
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    public void send(String to, String subject, String html) {
        try {
            String url = "https://api.resend.com/emails";

            HttpHeaders headers = new HttpHeaders();
            headers.set("Authorization", "Bearer " + mailApiKey);
            headers.setContentType(MediaType.APPLICATION_JSON);

            Map<String, Object> bodyMap = new HashMap<>();
            bodyMap.put("from", fromEmail);
            bodyMap.put("to", List.of(to));
            bodyMap.put("subject", subject);
            bodyMap.put("html", html);

            String body = objectMapper.writeValueAsString(bodyMap);

            HttpEntity<String> entity = new HttpEntity<>(body, headers);
            restTemplate.postForEntity(url, entity, String.class);

        } catch (Exception e) {
            log.error("Failed to send email to {}: {}", to, e.getMessage(), e);
            throw new RuntimeException("Failed to send email to: " + to, e);
        }
    }
}
