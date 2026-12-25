package com.vendora.payment.internal;

import java.math.BigDecimal;

public record PaymentStart(Long orderId, BigDecimal amount, String currency, String buyerEmail, Mode mode,
                           String successUrl, String cancelUrl) {

    /** WEB_PAGE: the provider's page (redirectUrl). MOBILE_SHEET: paid inside the app (clientSecret). */
    public enum Mode { WEB_PAGE, MOBILE_SHEET }
}
