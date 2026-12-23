package com.vendora.mail.internal;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.vendora.mail.EmailSender;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;
import java.util.List;
import java.util.Map;

/** Default sender (no Spring profile set in prod): Resend HTTP API. */
@Slf4j
@Component
@Profile("!dev")
public class ResendEmailSender implements EmailSender {

    private final String fromEmail;
    private final String mailApiKey;
    private final String url;
    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public ResendEmailSender(@Value("${app.mail.from}") String fromEmail,
                             @Value("${app.resend.api-key}") String mailApiKey,
                             @Value("${app.resend.base-url}") String baseUrl,
                             @Value("${app.resend.read-timeout-ms}") long readTimeoutMs) {
        this.fromEmail = fromEmail;
        this.mailApiKey = mailApiKey;
        this.url = baseUrl + "/emails";
        SimpleClientHttpRequestFactory requests = new SimpleClientHttpRequestFactory();
        requests.setConnectTimeout(Duration.ofSeconds(3));
        requests.setReadTimeout(Duration.ofMillis(readTimeoutMs));
        this.restTemplate = new RestTemplate(requests);
    }

    @Override
    public void send(String to, String subject, String html, String idempotencyKey) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(mailApiKey);
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (idempotencyKey != null) {
            headers.set("Idempotency-Key", idempotencyKey);
        }
        try {
            String body = objectMapper.writeValueAsString(
                    Map.of("from", fromEmail, "to", List.of(to), "subject", subject, "html", html));
            restTemplate.postForEntity(url, new HttpEntity<>(body, headers), String.class);
        } catch (RestClientResponseException e) {
            handleRefusal(e, idempotencyKey);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Mail could not be written as JSON");
        }
    }

    /** The response body can repeat the address, so only the status and Resend's error name go further. */
    private void handleRefusal(RestClientResponseException e, String idempotencyKey) {
        int status = e.getStatusCode().value();
        String name = errorName(e.getResponseBodyAsString());
        if (status == 409 && "invalid_idempotent_request".equals(name)) {
            // The key was used in the last 24 h with other content (the data changed between two tries): it is out already.
            log.info("[Mail] {} was already sent", idempotencyKey);
            return;
        }
        if (status == 400 || status == 422) {
            log.error("[Mail] {} refused as invalid ({} {}), not retried", idempotencyKey, status, name);
            return;
        }
        throw new IllegalStateException("Resend answered " + status + " " + name);
    }

    private String errorName(String body) {
        try {
            return objectMapper.readTree(body).path("name").asText("");
        } catch (JsonProcessingException e) {
            return "";
        }
    }
}
