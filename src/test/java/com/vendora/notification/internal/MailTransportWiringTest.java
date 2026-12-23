package com.vendora.notification.internal;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vendora.mail.EmailSender;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.sns.SnsClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class MailTransportWiringTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(DirectMailTransport.class, SnsMailTransport.class, SnsConfig.class)
            .withBean(EmailSender.class, () -> mock(EmailSender.class))
            .withBean(ObjectMapper.class, ObjectMapper::new);

    @Test
    void nothing_set_sends_directly_and_builds_no_aws_client() {
        runner.run(ctx -> assertThat(ctx).hasSingleBean(DirectMailTransport.class)
                .doesNotHaveBean(SnsMailTransport.class).doesNotHaveBean(SnsClient.class));
    }

    @Test
    void sns_takes_its_region_from_the_topic() {
        runner.withPropertyValues("app.mail.transport=sns", "app.mail.sns-topic-arn=" + SnsMailTransportTest.TOPIC)
                .run(ctx -> {
                    assertThat(ctx).hasSingleBean(SnsMailTransport.class).doesNotHaveBean(DirectMailTransport.class);
                    assertThat(ctx.getBean(SnsClient.class).serviceClientConfiguration().region()).isEqualTo(Region.EU_CENTRAL_1);
                });
    }

    @Test
    void sns_without_a_topic_does_not_start() {
        runner.withPropertyValues("app.mail.transport=sns", "app.mail.sns-topic-arn=").run(ctx -> assertThat(ctx).hasFailed());
    }

    @Test
    void an_unknown_transport_does_not_start_silently_without_mails() {
        runner.withPropertyValues("app.mail.transport=snss").run(ctx -> assertThat(ctx).doesNotHaveBean(MailTransport.class));
    }
}
