package com.vendora.mail;

public interface EmailSender {
    void send(String to, String subject, String html);
}
