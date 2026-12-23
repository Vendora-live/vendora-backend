package com.vendora.mailfunction;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestHandler;
import com.amazonaws.services.lambda.runtime.events.SQSBatchResponse;
import com.amazonaws.services.lambda.runtime.events.SQSEvent;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Sends the mails of the {@code notification-mail} queue, each key once. Failed messages are reported one by
 * one, so SQS repeats only those and moves them to the dead letter queue after its limit.
 *
 * <p>Needs: SNS subscription with raw message delivery, event source mapping with ReportBatchItemFailures,
 * a timeout above 10 x 13 s, and the environment variables RESEND_API_KEY, MAIL_FROM, SENT_MAILS_TABLE.
 */
public class NotificationMailHandler implements RequestHandler<SQSEvent, SQSBatchResponse> {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final ResendClient resend;
    private final SentMails sentMails;

    /** Called by Lambda. */
    public NotificationMailHandler() {
        this(new ResendClient("https://api.resend.com", env("RESEND_API_KEY"), env("MAIL_FROM"), Duration.ofSeconds(10)),
                new DynamoSentMails(DynamoDbClient.builder().httpClientBuilder(UrlConnectionHttpClient.builder()).build(),
                        env("SENT_MAILS_TABLE"), Clock.systemUTC()));
    }

    NotificationMailHandler(ResendClient resend, SentMails sentMails) {
        this.resend = resend;
        this.sentMails = sentMails;
    }

    private static String env(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Environment variable " + name + " is missing");
        }
        return value;
    }

    @Override
    public SQSBatchResponse handleRequest(SQSEvent event, Context context) {
        List<SQSBatchResponse.BatchItemFailure> failures = new ArrayList<>();
        for (SQSEvent.SQSMessage message : event.getRecords()) {
            try {
                handle(message.getBody());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                failures.add(new SQSBatchResponse.BatchItemFailure(message.getMessageId()));
            } catch (Exception e) {
                System.err.println("Message " + message.getMessageId() + " failed: " + e.getMessage());
                failures.add(new SQSBatchResponse.BatchItemFailure(message.getMessageId()));
            }
        }
        return new SQSBatchResponse(failures);
    }

    private void handle(String body) throws Exception {
        Mail mail = parse(body);
        if (sentMails.contains(mail.key())) {
            return;
        }
        resend.send(mail);
        try {
            sentMails.add(mail.key());
        } catch (RuntimeException e) {
            // The mail is out: failing here would only send it again. Resend still knows the key for 24 h.
            System.err.println("Mail " + mail.key() + " sent but not remembered: " + e.getMessage());
        }
    }

    /** Jackson's messages quote the input (address, content), so they are not passed on. */
    private static Mail parse(String body) {
        Mail mail;
        try {
            mail = JSON.readValue(body, Mail.class);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("not a mail message");
        }
        if (!mail.isComplete()) {
            throw new IllegalArgumentException("mail message with missing fields");
        }
        return mail;
    }
}
