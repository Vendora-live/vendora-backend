package com.vendora.notification.internal;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.sns.SnsClient;

/** AWS: the mail goes to the topic as JSON {key, to, subject, html}; functions/notification-mail sends it from the queue. */
@Component
@ConditionalOnProperty(name = "app.mail.transport", havingValue = "sns")
public class SnsMailTransport implements MailTransport {

    private final SnsClient sns;
    private final String topicArn;
    private final ObjectMapper objectMapper;

    public SnsMailTransport(SnsClient sns, @Value("${app.mail.sns-topic-arn}") String topicArn, ObjectMapper objectMapper) {
        this.sns = sns;
        this.topicArn = topicArn;
        this.objectMapper = objectMapper;
    }

    @Override
    public void send(OutgoingMail mail) {
        String message;
        try {
            message = objectMapper.writeValueAsString(mail);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Mail could not be written as JSON");
        }
        sns.publish(request -> request.topicArn(topicArn).message(message));
    }
}
