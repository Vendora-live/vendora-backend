package com.vendora.notification.internal;

import java.math.BigDecimal;

/** One order line for a mail: a plain value, because the mail is written after the read transaction ended. */
record OrderMailItem(String productName, int quantity, BigDecimal unitPrice) {
}
