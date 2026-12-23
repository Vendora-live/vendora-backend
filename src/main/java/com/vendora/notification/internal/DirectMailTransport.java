package com.vendora.notification.internal;

import com.vendora.mail.EmailSender;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Default: straight to the mail provider (local, Azure, and AWS until the queue exists). */
@Component
@ConditionalOnProperty(name = "app.mail.transport", havingValue = "direct", matchIfMissing = true)
@RequiredArgsConstructor
public class DirectMailTransport implements MailTransport {

    private final EmailSender emailSender;

    @Override
    public void send(OutgoingMail mail) {
        emailSender.send(mail.to(), mail.subject(), mail.html(), mail.key());
    }
}
