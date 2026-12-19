package com.vendora.checkout;

import com.vendora.order.dto.DtoOrder;
import com.vendora.order.dto.DtoOrderRequest;
import com.vendora.payment.PaidInfo;

/**
 * The order lifecycle steps that touch both orders and payments. Every step that changes an order
 * locks the master order row first, so a payment, a cancel and the unpaid-order expiry that arrive
 * together are applied one after the other and the later ones see what the earlier did.
 */
public interface CheckoutFacade {

    /** Cart -> PENDING order (one transaction: order, stock, coupon reservation, empty cart). */
    DtoOrder placeOrder(Long userId, DtoOrderRequest request);

    /** The order was paid. A repeat call does nothing. */
    void completePayment(Long masterOrderId, PaidInfo paid);

    /** The buyer cancels an unpaid order; refused when the money is already at the provider. */
    void cancelByBuyer(Long masterOrderId, Long userId);

    /** Cancels a PENDING order whose payment never came; false when it is paid, in flight or no longer PENDING. */
    boolean expireIfUnpaid(Long masterOrderId);
}
