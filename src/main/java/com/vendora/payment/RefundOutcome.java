package com.vendora.payment;

/**
 * UNKNOWN = no clear answer (timeout, provider error): the money may or may not have moved. Never treat it
 * as a failure, only ask again with the same key.
 */
public record RefundOutcome(Result result, String providerRefundId, String reason) {

    public enum Result { SUCCEEDED, REJECTED, UNKNOWN }

    public static RefundOutcome succeeded(String providerRefundId) {
        return new RefundOutcome(Result.SUCCEEDED, providerRefundId, null);
    }

    public static RefundOutcome rejected(String reason) {
        return new RefundOutcome(Result.REJECTED, null, reason);
    }

    public static RefundOutcome unknown(String reason) {
        return new RefundOutcome(Result.UNKNOWN, null, reason);
    }
}
