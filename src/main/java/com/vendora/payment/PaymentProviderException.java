package com.vendora.payment;

import com.vendora.payment.domain.PaymentProvider;
import com.vendora.shared.exception.BaseException;
import com.vendora.shared.exception.ErrorMessage;
import com.vendora.shared.exception.MessageType;

/** The provider could not be reached (try later) or refused the request (trying again will not help). */
public class PaymentProviderException extends BaseException {

    private PaymentProviderException(MessageType type, PaymentProvider provider, Throwable cause) {
        super(new ErrorMessage(type, provider.name()));
        initCause(cause);
    }

    public static PaymentProviderException unavailable(PaymentProvider provider, Throwable cause) {
        return new PaymentProviderException(MessageType.PAYMENT_PROVIDER_UNAVAILABLE, provider, cause);
    }

    public static PaymentProviderException refused(PaymentProvider provider, Throwable cause) {
        return new PaymentProviderException(MessageType.PAYMENT_FAILED, provider, cause);
    }

    public boolean isOutage() {
        return getMessageType() == MessageType.PAYMENT_PROVIDER_UNAVAILABLE;
    }
}
