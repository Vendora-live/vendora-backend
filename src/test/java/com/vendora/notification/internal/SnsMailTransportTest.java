package com.vendora.notification.internal;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.sns.SnsClient;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Map;
import java.util.stream.Collectors;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.junit.jupiter.api.Assertions.*;

/** The AWS SDK talks to WireMock here; the real topic -> queue wiring is Terraform's (Phase 6). */
@WireMockTest
public class SnsMailTransportTest {

    public static final String TOPIC = "arn:aws:sns:eu-central-1:123456789012:vendora-events";
    public static final String OK = "<PublishResponse xmlns=\"http://sns.amazonaws.com/doc/2010-03-31/\"><PublishResult>"
            + "<MessageId>m-1</MessageId></PublishResult></PublishResponse>";

    private SnsMailTransport transport;

    public static SnsClient client(String url) {
        return SnsClient.builder().endpointOverride(URI.create(url)).region(Region.EU_CENTRAL_1)
                .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("test", "test")))
                .overrideConfiguration(c -> c.retryStrategy(software.amazon.awssdk.retries.DefaultRetryStrategy.doNotRetry()))
                .build();
    }

    @BeforeEach
    void setUp(WireMockRuntimeInfo wm) {
        transport = new SnsMailTransport(client(wm.getHttpBaseUrl()), TOPIC, new ObjectMapper());
    }

    @Test
    void publishes_the_finished_mail_as_json() throws Exception {
        stubFor(post("/").willReturn(okXml(OK)));

        transport.send(new OutgoingMail("e1:order-confirmation:7", "buyer@test.com", "Siparişiniz", "<p>ş</p>"));

        String body = findAll(postRequestedFor(urlEqualTo("/"))).get(0).getBodyAsString();
        Map<String, String> form = Arrays.stream(body.split("&")).map(p -> p.split("=", 2))
                .collect(Collectors.toMap(p -> p[0], p -> URLDecoder.decode(p[1], StandardCharsets.UTF_8)));
        assertEquals("Publish", form.get("Action"));
        assertEquals(TOPIC, form.get("TopicArn"));
        JsonNode message = new ObjectMapper().readTree(form.get("Message"));
        assertEquals(new ObjectMapper().readTree("{\"key\":\"e1:order-confirmation:7\",\"to\":\"buyer@test.com\","
                + "\"subject\":\"Siparişiniz\",\"html\":\"<p>ş</p>\"}"), message);
    }

    @Test
    void an_unconfirmed_publish_is_an_error_so_the_event_stays_open() {
        stubFor(post("/").willReturn(serverError()));

        assertThrows(RuntimeException.class, () -> transport.send(new OutgoingMail("k", "a@b.c", "s", "h")));
    }
}
