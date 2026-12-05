package com.vendora.services;

import com.vendora.mail.EmailSender;
import com.vendora.services.impl.EmailServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class EmailServiceImplTest {

    private EmailSender sender;
    private EmailServiceImpl service;

    @BeforeEach
    void setUp() {
        sender = mock(EmailSender.class);
        service = new EmailServiceImpl(sender);
        ReflectionTestUtils.setField(service, "baseUrl", "http://localhost:4200");
    }

    @Test
    void verification_mail_contains_verify_link_with_token() {
        service.sendVerificationEmail("u@test.com", "tok-123", "en");

        ArgumentCaptor<String> html = ArgumentCaptor.forClass(String.class);
        verify(sender).send(org.mockito.ArgumentMatchers.eq("u@test.com"), anyString(), html.capture());
        assertTrue(html.getValue().contains("http://localhost:4200/verify-email?token=tok-123"));
    }

    @Test
    void reset_mail_contains_reset_link_with_token() {
        service.sendPasswordResetEmail("u@test.com", "tok-456", "tr");

        ArgumentCaptor<String> html = ArgumentCaptor.forClass(String.class);
        verify(sender).send(org.mockito.ArgumentMatchers.eq("u@test.com"), anyString(), html.capture());
        assertTrue(html.getValue().contains("http://localhost:4200/reset-password?token=tok-456"));
    }
}
