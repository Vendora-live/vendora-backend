package com.vendora.payment.internal.iyzico;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.vendora.payment.PaymentProviderException;
import com.vendora.payment.domain.PaymentProvider;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Duration;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

/**
 * Signed JSON calls to iyzico. Not their SDK: its timeout is fixed at 140 s and it brings a pile of old javax
 * libraries. Returns every readable answer, also a "failure"; no usable answer is an outage.
 */
class IyzicoClient {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration ANSWER_TIMEOUT = Duration.ofSeconds(20);
    private static final String TOO_MANY_REQUESTS = "50000";

    private final HttpClient http = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1).connectTimeout(CONNECT_TIMEOUT).build();
    private final String apiKey;
    private final String secretKey;
    private final String baseUrl;
    private final ObjectMapper json;

    IyzicoClient(String apiKey, String secretKey, String baseUrl, ObjectMapper json) {
        this.apiKey = apiKey;
        this.secretKey = secretKey;
        this.baseUrl = baseUrl;
        this.json = json;
    }

    JsonNode post(String path, JsonNode request) {
        String body = request.toString();
        return send(builder(path, "", body).POST(HttpRequest.BodyPublishers.ofString(body)));
    }

    JsonNode get(String path, String query) {
        return send(builder(path, "?" + query, "").GET());
    }

    /** The query is not part of the signature; with it iyzico answers 401. */
    private HttpRequest.Builder builder(String path, String query, String body) {
        String random = UUID.randomUUID().toString();
        String credentials = "apiKey:" + apiKey + "&randomKey:" + random + "&signature:" + sign(random + path + body);
        return HttpRequest.newBuilder(URI.create(baseUrl + path + query))
                .timeout(ANSWER_TIMEOUT)
                .header("Authorization", "IYZWSv2 "
                        + Base64.getEncoder().encodeToString(credentials.getBytes(StandardCharsets.UTF_8)))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json");
    }

    String secretKey() {
        return secretKey;
    }

    String sign(String text) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secretKey.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(text.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private JsonNode send(HttpRequest.Builder request) {
        try {
            HttpResponse<String> response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
            JsonNode answer = response.statusCode() >= 500 ? null : json.readTree(response.body());
            if (answer == null || !answer.isObject() || TOO_MANY_REQUESTS.equals(answer.path("errorCode").asText())) {
                throw outage(new IOException("HTTP " + response.statusCode()));
            }
            return answer;
        } catch (IOException e) {
            throw outage(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw outage(e);
        }
    }

    private static PaymentProviderException outage(Exception cause) {
        return PaymentProviderException.unavailable(PaymentProvider.IYZICO, cause);
    }
}
