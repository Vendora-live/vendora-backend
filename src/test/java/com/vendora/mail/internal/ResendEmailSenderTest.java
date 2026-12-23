package com.vendora.mail.internal;

import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.junit.jupiter.api.Assertions.*;

@WireMockTest
class ResendEmailSenderTest {

    private static final String TO = "buyer@test.com";
    private ResendEmailSender sender;

    @BeforeEach
    void setUp(WireMockRuntimeInfo wm) {
        sender = new ResendEmailSender("info@test.local", "re_dummy", wm.getHttpBaseUrl(), 10_000);
    }

    private void resendAnswers(int status, String errorName) {
        stubFor(post("/emails").willReturn(jsonResponse(
                "{\"name\":\"" + errorName + "\",\"message\":\"about " + TO + "\"}", status)));
    }

    @Test
    void sends_the_mail_with_its_idempotency_key() {
        stubFor(post("/emails").willReturn(okJson("{\"id\":\"1\"}")));

        sender.send(TO, "Konu ş", "<p>ğ</p>", "key-1");

        verify(1, postRequestedFor(urlEqualTo("/emails"))
                .withHeader("Authorization", equalTo("Bearer re_dummy"))
                .withHeader("Idempotency-Key", equalTo("key-1"))
                .withRequestBody(equalToJson("{\"from\":\"info@test.local\",\"to\":[\"" + TO
                        + "\"],\"subject\":\"Konu ş\",\"html\":\"<p>ğ</p>\"}")));
    }

    @Test
    void account_mails_have_no_key() {
        stubFor(post("/emails").willReturn(okJson("{}")));

        sender.send(TO, "s", "h");

        verify(1, postRequestedFor(urlEqualTo("/emails")).withoutHeader("Idempotency-Key"));
    }

    @Test
    void same_key_with_other_content_means_already_sent() {
        resendAnswers(409, "invalid_idempotent_request");

        assertDoesNotThrow(() -> sender.send(TO, "s", "h", "key-1"));
    }

    @Test
    void same_key_still_in_progress_is_retried_later() {
        resendAnswers(409, "concurrent_idempotent_requests");

        assertThrows(RuntimeException.class, () -> sender.send(TO, "s", "h", "key-1"));
    }

    @Test
    void a_mail_resend_calls_invalid_is_given_up_because_no_retry_can_help() {
        resendAnswers(422, "validation_error");

        assertDoesNotThrow(() -> sender.send(TO, "s", "h", "key-1"));
    }

    @Test
    void provider_errors_are_thrown_without_the_address() {
        for (int status : new int[]{401, 403, 429, 500, 503}) {
            resendAnswers(status, "some_error");

            RuntimeException ex = assertThrows(RuntimeException.class, () -> sender.send(TO, "s", "h", "key-1"));

            for (Throwable t = ex; t != null; t = t.getCause()) {
                assertFalse(String.valueOf(t.getMessage()).contains(TO), t.toString());
            }
        }
    }

    @Test
    void a_slow_provider_times_out(WireMockRuntimeInfo wm) {
        stubFor(post("/emails").willReturn(okJson("{}").withFixedDelay(5000)));

        ResendEmailSender impatient = new ResendEmailSender("info@test.local", "re_dummy", wm.getHttpBaseUrl(), 300);
        long start = System.nanoTime();
        assertThrows(RuntimeException.class, () -> impatient.send(TO, "s", "h", "key-1"));
        assertTrue(System.nanoTime() - start < 4_500_000_000L);
    }
}
