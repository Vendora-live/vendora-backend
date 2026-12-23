package com.vendora.mailfunction;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/** Error messages never contain the address or the provider's answer, which can repeat it. */
class ResendClient {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    private final URI url;
    private final String apiKey;
    private final String from;
    private final Duration timeout;

    ResendClient(String baseUrl, String apiKey, String from, Duration timeout) {
        this.url = URI.create(baseUrl + "/emails");
        this.apiKey = apiKey;
        this.from = from;
        this.timeout = timeout;
    }

    /** Returns when the mail is out (now or earlier with the same key), throws otherwise. */
    void send(Mail mail) throws IOException, InterruptedException {
        String body = JSON.writeValueAsString(
                Map.of("from", from, "to", List.of(mail.to()), "subject", mail.subject(), "html", mail.html()));
        HttpResponse<String> response = http.send(HttpRequest.newBuilder(url).timeout(timeout)
                .header("Authorization", "Bearer " + apiKey)
                .header("Content-Type", "application/json")
                .header("Idempotency-Key", mail.key())
                .POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());

        int status = response.statusCode();
        if (status / 100 == 2) {
            return;
        }
        String error = errorName(response.body());
        if (status == 409 && error.equals("invalid_idempotent_request")) {
            return; // the key was used with other content: that mail is out already
        }
        throw new IOException("Resend answered " + status + " " + error);
    }

    private static String errorName(String body) {
        try {
            return JSON.readTree(body).path("name").asText("");
        } catch (JsonProcessingException e) {
            return "";
        }
    }
}
