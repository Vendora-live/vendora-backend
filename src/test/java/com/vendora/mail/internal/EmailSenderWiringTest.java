package com.vendora.mail.internal;

import com.vendora.mail.EmailSender;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.mail.javamail.JavaMailSender;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.mockito.Mockito.mock;
import static org.assertj.core.api.Assertions.assertThat;

/** Prod sets no Spring profile, so the default context must keep sending through Resend. */
class EmailSenderWiringTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(ResendEmailSender.class, SmtpEmailSender.class)
            .withBean(JavaMailSender.class, () -> mock(JavaMailSender.class))
            .withPropertyValues("app.mail.from=info@test.local", "app.resend.api-key=re_dummy", "app.resend.base-url=http://localhost:1", "app.resend.read-timeout-ms=10000");

    @Test
    void default_profile_wires_resend_sender() {
        runner.run(ctx -> {
            assertThat(ctx).hasSingleBean(EmailSender.class);
            assertInstanceOf(ResendEmailSender.class, ctx.getBean(EmailSender.class));
        });
    }

    @Test
    void dev_profile_wires_smtp_sender() {
        runner.withInitializer(c -> c.getEnvironment().setActiveProfiles("dev")).run(ctx -> {
            assertThat(ctx).hasSingleBean(EmailSender.class);
            assertInstanceOf(SmtpEmailSender.class, ctx.getBean(EmailSender.class));
        });
    }
}
