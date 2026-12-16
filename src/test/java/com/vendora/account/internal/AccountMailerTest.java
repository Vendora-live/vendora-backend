package com.vendora.account.internal;

import com.vendora.mail.EmailSender;
import com.vendora.mail.MailLayout;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/** Pins the exact subject and HTML of the three auth mails (golden files under src/test/resources/mail-golden). */
class AccountMailerTest {

    private void check(String golden, String subject, Consumer<AccountMailer> send) throws IOException {
        EmailSender sender = mock(EmailSender.class);
        MailLayout layout = new MailLayout(sender);
        ReflectionTestUtils.setField(layout, "baseUrl", "http://localhost:4200");

        send.accept(new AccountMailer(layout));

        ArgumentCaptor<String> subjectCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> htmlCaptor = ArgumentCaptor.forClass(String.class);
        verify(sender).send(org.mockito.ArgumentMatchers.eq("u@test.com"), subjectCaptor.capture(), htmlCaptor.capture());
        assertEquals(subject, subjectCaptor.getValue());
        try (InputStream in = getClass().getResourceAsStream("/mail-golden/" + golden + ".html")) {
            assertEquals(new String(in.readAllBytes(), StandardCharsets.UTF_8), htmlCaptor.getValue());
        }
    }

    @Test
    void verification_en() throws IOException {
        check("verification-en", "Verify your Vendora account", m -> m.sendVerificationEmail("u@test.com", "tok-123", "en"));
    }

    @Test
    void verification_tr() throws IOException {
        check("verification-tr", "Vendora hesabını doğrula", m -> m.sendVerificationEmail("u@test.com", "tok-123", "tr"));
    }

    @Test
    void password_reset_en() throws IOException {
        check("reset-en", "Password Reset Request - Vendora", m -> m.sendPasswordResetEmail("u@test.com", "tok-456", "en"));
    }

    @Test
    void password_reset_tr() throws IOException {
        check("reset-tr", "Şifre Sıfırlama Talebi - Vendora", m -> m.sendPasswordResetEmail("u@test.com", "tok-456", "tr"));
    }

    @Test
    void welcome_en() throws IOException {
        check("welcome-en", "Welcome to Vendora!", m -> m.sendWelcomeEmail("u@test.com", "en"));
    }

    @Test
    void welcome_tr() throws IOException {
        check("welcome-tr", "Vendora'ya Hoş Geldiniz!", m -> m.sendWelcomeEmail("u@test.com", "tr"));
    }

    private String sentHtml(Consumer<AccountMailer> send) {
        EmailSender sender = mock(EmailSender.class);
        MailLayout layout = new MailLayout(sender);
        ReflectionTestUtils.setField(layout, "baseUrl", "http://localhost:4200");
        send.accept(new AccountMailer(layout));
        ArgumentCaptor<String> html = ArgumentCaptor.forClass(String.class);
        verify(sender).send(org.mockito.ArgumentMatchers.eq("u@test.com"), org.mockito.ArgumentMatchers.anyString(), html.capture());
        return html.getValue();
    }

    @Test
    void verification_mail_contains_verify_link_with_token() {
        assertTrue(sentHtml(m -> m.sendVerificationEmail("u@test.com", "tok-123", "en"))
                .contains("http://localhost:4200/verify-email?token=tok-123"));
    }

    @Test
    void reset_mail_contains_reset_link_with_token() {
        assertTrue(sentHtml(m -> m.sendPasswordResetEmail("u@test.com", "tok-456", "tr"))
                .contains("http://localhost:4200/reset-password?token=tok-456"));
    }
}
