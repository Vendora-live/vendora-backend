package com.vendora.mailfunction;

import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;

import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@WireMockTest
class DynamoSentMailsTest {

    private DynamoSentMails sentMails;

    @BeforeEach
    void setUp(WireMockRuntimeInfo wm) {
        DynamoDbClient client = DynamoDbClient.builder().endpointOverride(URI.create(wm.getHttpBaseUrl()))
                .region(Region.EU_CENTRAL_1)
                .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("test", "test"))).build();
        sentMails = new DynamoSentMails(client, "processed_messages",
                Clock.fixed(Instant.ofEpochSecond(1_000_000), ZoneOffset.UTC));
    }

    private static com.github.tomakehurst.wiremock.client.MappingBuilder action(String name) {
        return post("/").withHeader("X-Amz-Target", equalTo("DynamoDB_20120810." + name));
    }

    @Test
    void remembersTheKeyForSevenDays() {
        stubFor(action("PutItem").willReturn(okJson("{}")));

        sentMails.add("k1");

        verify(1, postRequestedFor(urlEqualTo("/")).withRequestBody(equalToJson(
                "{\"TableName\":\"processed_messages\",\"Item\":{\"mail_key\":{\"S\":\"k1\"},"
                        + "\"expires_at\":{\"N\":\"" + (1_000_000 + 7 * 24 * 3600) + "\"}}}")));
    }

    @Test
    void findsOnlyKnownKeys() {
        stubFor(action("GetItem").willReturn(okJson("{}")));
        stubFor(action("GetItem").withRequestBody(matchingJsonPath("$.Key.mail_key.S", equalTo("k1")))
                .willReturn(okJson("{\"Item\":{\"mail_key\":{\"S\":\"k1\"}}}")));

        assertTrue(sentMails.contains("k1"));
        assertFalse(sentMails.contains("k2"));
        verify(2, postRequestedFor(urlEqualTo("/")).withRequestBody(matchingJsonPath("$.ConsistentRead", equalTo("true"))));
    }
}
