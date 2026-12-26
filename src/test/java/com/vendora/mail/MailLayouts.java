package com.vendora.mail;

/** The layout as it runs in production, with addresses a test can recognise. */
public final class MailLayouts {

    private MailLayouts() {
    }

    public static MailLayout standard(EmailSender sender) {
        return new MailLayout(sender, "http://localhost:4200", "http://localhost:8080",
                "https://www.instagram.com/vendora", "help@vendora.test");
    }

    public static MailLayout withoutContact() {
        return new MailLayout(null, "http://localhost:4200", "http://localhost:8080", "", "");
    }
}
