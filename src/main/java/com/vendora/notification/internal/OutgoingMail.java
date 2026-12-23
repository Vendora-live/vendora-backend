package com.vendora.notification.internal;

/**
 * A finished mail.
 *
 * @param key {@code <eventId>:<mail type>:<recipient id>}: the same on every retry, so the mail goes out once
 */
public record OutgoingMail(String key, String to, String subject, String html) {
}
