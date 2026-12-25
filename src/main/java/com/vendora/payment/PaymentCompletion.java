package com.vendora.payment;

/**
 * "This order was paid." Defined here, implemented by checkout (like {@code account.StoreIdLookup}):
 * payment needs to complete an order but must not depend on how orders are completed.
 * Safe to call twice for the same payment; money the order does not wait for is refunded.
 */
public interface PaymentCompletion {

    void completePayment(Long masterOrderId, PaidInfo paid);
}
