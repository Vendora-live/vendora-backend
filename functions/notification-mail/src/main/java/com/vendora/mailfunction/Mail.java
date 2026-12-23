package com.vendora.mailfunction;

/** The queue message, written by the backend's SnsMailTransport. */
record Mail(String key, String to, String subject, String html) {

    boolean isComplete() {
        return key != null && to != null && subject != null && html != null;
    }
}
