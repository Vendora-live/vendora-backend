package com.vendora.notification.internal;

/** Strategy: how a finished mail leaves the application. Chosen by {@code app.mail.transport}. */
public interface MailTransport {

    /** Returns once the other side has taken the mail; throws when it has not, so the event is retried. */
    void send(OutgoingMail mail);
}
