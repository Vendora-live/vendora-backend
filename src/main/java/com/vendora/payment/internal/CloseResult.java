package com.vendora.payment.internal;

/** CANNOT_CLOSE: this provider has no way to close an open payment; a late payment is refunded instead. */
public enum CloseResult {

    CLOSED,
    ALREADY_PAID,
    CANNOT_CLOSE
}
