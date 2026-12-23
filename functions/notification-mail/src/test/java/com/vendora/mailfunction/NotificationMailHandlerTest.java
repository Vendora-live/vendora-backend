package com.vendora.mailfunction;

import com.amazonaws.services.lambda.runtime.events.SQSBatchResponse;
import com.amazonaws.services.lambda.runtime.events.SQSEvent;
import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.junit.jupiter.api.Assertions.assertEquals;

@WireMockTest
class NotificationMailHandlerTest {

    private final Set<String> table = new HashSet<>();
    private boolean tableDown;
    private NotificationMailHandler handler;

    @BeforeEach
    void setUp(WireMockRuntimeInfo wm) {
        SentMails sentMails = new SentMails() {
            @Override
            public boolean contains(String key) {
                return table.contains(key);
            }

            @Override
            public void add(String key) {
                if (tableDown) throw new IllegalStateException("table is down");
                table.add(key);
            }
        };
        handler = new NotificationMailHandler(
                new ResendClient(wm.getHttpBaseUrl(), "re_dummy", "info@test.local", Duration.ofSeconds(3)), sentMails);
        stubFor(post("/emails").willReturn(okJson("{\"id\":\"1\"}")));
    }

    private static SQSEvent.SQSMessage message(String id, String body) {
        SQSEvent.SQSMessage message = new SQSEvent.SQSMessage();
        message.setMessageId(id);
        message.setBody(body);
        return message;
    }

    private static SQSEvent.SQSMessage mail(String id, String key) {
        return message(id, "{\"key\":\"" + key + "\",\"to\":\"" + key + "@test.com\",\"subject\":\"Konu ş\",\"html\":\"<p>ğ</p>\"}");
    }

    /** Ids of the messages the queue must deliver again. */
    private List<String> handle(SQSEvent.SQSMessage... messages) {
        SQSEvent event = new SQSEvent();
        event.setRecords(Arrays.asList(messages));
        SQSBatchResponse response = handler.handleRequest(event, null);
        return response.getBatchItemFailures().stream().map(SQSBatchResponse.BatchItemFailure::getItemIdentifier).toList();
    }

    @Test
    void sendsTheMailWithItsKey() {
        assertEquals(List.of(), handle(mail("m1", "k1")));

        verify(1, postRequestedFor(urlEqualTo("/emails"))
                .withHeader("Authorization", equalTo("Bearer re_dummy"))
                .withHeader("Idempotency-Key", equalTo("k1"))
                .withRequestBody(equalToJson("{\"from\":\"info@test.local\",\"to\":[\"k1@test.com\"],"
                        + "\"subject\":\"Konu ş\",\"html\":\"<p>ğ</p>\"}")));
    }

    @Test
    void sameMessageTwiceSendsOneMail() {
        assertEquals(List.of(), handle(mail("m1", "k1"), mail("m2", "k1")));
        assertEquals(List.of(), handle(mail("m3", "k1")));

        verify(1, postRequestedFor(urlEqualTo("/emails")));
    }

    @Test
    void oneBadMessageDoesNotRetryOthers() {
        stubFor(post("/emails").withHeader("Idempotency-Key", equalTo("refused")).willReturn(serverError()));

        assertEquals(List.of("bad-json", "no-key", "m-refused"),
                handle(mail("m1", "k1"), message("bad-json", "{"), message("no-key", "{\"to\":\"a@b.c\"}"),
                        mail("m-refused", "refused"), mail("m2", "k2")));
        assertEquals(Set.of("k1", "k2"), table);
    }

    @Test
    void aMailThatResendRefusesGoesBackSoItEndsInTheDeadLetterQueue() {
        stubFor(post("/emails").willReturn(jsonResponse("{\"name\":\"validation_error\"}", 422)));

        assertEquals(List.of("m1"), handle(mail("m1", "k1")));
        assertEquals(Set.of(), table);
    }

    @Test
    void sameKeyWithOtherContentWasAlreadySent() {
        stubFor(post("/emails").willReturn(jsonResponse("{\"name\":\"invalid_idempotent_request\"}", 409)));

        assertEquals(List.of(), handle(mail("m1", "k1")));
        assertEquals(Set.of("k1"), table);
    }

    @Test
    void sameKeyStillInProgressIsRetried() {
        stubFor(post("/emails").willReturn(jsonResponse("{\"name\":\"concurrent_idempotent_requests\"}", 409)));

        assertEquals(List.of("m1"), handle(mail("m1", "k1")));
    }

    @Test
    void aSlowProviderIsRetriedLater() {
        stubFor(post("/emails").willReturn(okJson("{}").withFixedDelay(5000)));

        assertEquals(List.of("m1"), handle(mail("m1", "k1")));
    }

    @Test
    void aSentMailIsNotRepeatedBecauseTheTableCouldNotBeWritten() {
        tableDown = true;

        assertEquals(List.of(), handle(mail("m1", "k1")));
    }
}
