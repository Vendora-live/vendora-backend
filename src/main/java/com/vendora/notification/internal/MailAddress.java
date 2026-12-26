package com.vendora.notification.internal;

/** As much of the delivery address as a mail may show: a forwarded mail must not give away door number and phone. */
record MailAddress(String name, String district, String city) {
}
