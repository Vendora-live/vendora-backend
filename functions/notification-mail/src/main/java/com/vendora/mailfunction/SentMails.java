package com.vendora.mailfunction;

/** The mails that already went out, by key. */
interface SentMails {

    boolean contains(String key);

    void add(String key);
}
