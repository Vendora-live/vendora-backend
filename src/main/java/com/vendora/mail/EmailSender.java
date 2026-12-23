package com.vendora.mail;

public interface EmailSender {

    /**
     * Throws when the mail may still go out on a later try; never puts the address in a log or message.
     *
     * @param idempotencyKey same key = same mail, sent once by providers that support it; null = no such protection
     */
    void send(String to, String subject, String html, String idempotencyKey);

    default void send(String to, String subject, String html) {
        send(to, subject, html, null);
    }
}
