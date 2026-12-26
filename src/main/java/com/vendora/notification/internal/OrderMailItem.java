package com.vendora.notification.internal;

import java.math.BigDecimal;

/** One order line for a mail: a plain value, because the mail is written after the read transaction ended. */
record OrderMailItem(Long productId, String imageUrl, String storeName, String productName, int quantity,
                     BigDecimal unitPrice) {
}
