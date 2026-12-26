package com.vendora.notification.internal;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.google.auth.oauth2.ServiceAccountCredentials;
import com.vendora.notification.domain.Notification;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;

/**
 * Firebase Cloud Messaging, HTTP v1. Not their Admin SDK: it brings the clients of a whole cloud platform for one call.
 * Exists only when the key is set.
 */
@Slf4j
@Component
@ConditionalOnExpression("!'${firebase.credentials:}'.isBlank()")
class FcmClient {

    private static final String SCOPE = "https://www.googleapis.com/auth/firebase.messaging";
    /** Shorter than a day-old piece of news is worth; a phone that is off longer finds it in the bell. */
    private static final String KEEP_TRYING = "86400s";

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final ServiceAccountCredentials key;
    private final URI address;
    private final ObjectMapper json;

    /** A key that cannot be read stops the start: better than push messages that silently never leave. */
    FcmClient(@Value("${firebase.credentials}") String credentials, @Value("${firebase.base-url}") String baseUrl,
              ResourceLoader resources, ObjectMapper json) throws IOException {
        try (InputStream file = resources.getResource(credentials).getInputStream()) {
            this.key = (ServiceAccountCredentials) ServiceAccountCredentials.fromStream(file).createScoped(List.of(SCOPE));
        }
        this.address = URI.create(baseUrl + "/v1/projects/" + key.getProjectId() + "/messages:send");
        this.json = json;
    }

    /**
     * @return false when the app is no longer on that phone
     * @throws IOException worth another try later
     */
    boolean send(String installationId, Notification n, PushText text) throws IOException, InterruptedException {
        key.refreshIfExpired();
        HttpResponse<String> response = http.send(HttpRequest.newBuilder(address)
                .timeout(Duration.ofSeconds(10))
                .header("Authorization", "Bearer " + key.getAccessToken().getTokenValue())
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(message(installationId, n, text).toString()))
                .build(), HttpResponse.BodyHandlers.ofString());
        int status = response.statusCode();
        if (status == 200) {
            return true;
        }
        String reason = reason(response.body());
        if (status == 404 && reason.equals("UNREGISTERED")) { // any other 404 is a wrong project, not a lost phone
            return false;
        }
        if (status == 400) { // the same message would be refused again
            log.error("[Push] Notification {} refused: {}", n.getId(), reason);
            return true;
        }
        throw new IOException("Firebase answered " + status + " " + reason);
    }

    private ObjectNode message(String installationId, Notification n, PushText text) {
        ObjectNode root = json.createObjectNode();
        ObjectNode message = root.putObject("message").put("fid", installationId);
        message.putObject("notification").put("title", text.title()).put("body", text.body());

        ObjectNode data = message.putObject("data"); // strings only; what the app needs to open the right page
        data.put("id", n.getId().toString());
        data.put("userId", n.getUserId().toString());
        data.put("type", n.getType().name());
        if (n.getOrderId() != null) {
            data.put("orderId", n.getOrderId().toString());
        }

        ObjectNode android = message.putObject("android").put("priority", "HIGH").put("ttl", KEEP_TRYING);
        android.putObject("notification").put("tag", n.getId().toString()); // sent twice still shows once
        return root;
    }

    private String reason(String body) {
        try {
            JsonNode error = json.readTree(body).path("error");
            for (JsonNode detail : error.path("details")) {
                if (detail.hasNonNull("errorCode")) {
                    return detail.get("errorCode").asText();
                }
            }
            return error.path("status").asText("unknown");
        } catch (IOException e) {
            return "unreadable";
        }
    }
}
