package com.vendora.order.domain;

import com.vendora.shared.exception.BaseException;
import com.vendora.shared.exception.ErrorMessage;
import com.vendora.shared.exception.MessageType;

/**
 * State pattern for a sub-order: one constant per status, each knows which transitions it allows.
 * An operation returns the new status or throws ORDER_TRANSITION_NOT_ALLOWED. PARTIALLY_SHIPPED
 * exists only on master orders, so it has no state here.
 */
public enum SubOrderState {

    PENDING(OrderStatus.PENDING) {
        @Override public OrderStatus pay() { return OrderStatus.PAID; }
        @Override public OrderStatus cancel() { return OrderStatus.CANCELLED; }
    },
    PAID(OrderStatus.PAID) {
        @Override public OrderStatus ship() { return OrderStatus.SHIPPED; }
        @Override public OrderStatus cancel() { return OrderStatus.CANCELLED; }
    },
    SHIPPED(OrderStatus.SHIPPED) {
        @Override public OrderStatus unship() { return OrderStatus.PAID; }
        @Override public OrderStatus deliver(boolean allShipments) { return delivered(allShipments); }
    },
    PARTIALLY_DELIVERED(OrderStatus.PARTIALLY_DELIVERED) {
        @Override public OrderStatus deliver(boolean allShipments) { return delivered(allShipments); }
    },
    DELIVERED(OrderStatus.DELIVERED) {
        @Override public OrderStatus refund(boolean allItems) { return refunded(allItems); }
    },
    PARTIALLY_REFUNDED(OrderStatus.PARTIALLY_REFUNDED) {
        @Override public OrderStatus refund(boolean allItems) { return refunded(allItems); }
    },
    REFUNDED(OrderStatus.REFUNDED),
    CANCELLED(OrderStatus.CANCELLED);

    private final OrderStatus status;

    SubOrderState(OrderStatus status) {
        this.status = status;
    }

    public static SubOrderState of(OrderStatus status) {
        for (SubOrderState state : values()) {
            if (state.status == status) return state;
        }
        throw notAllowed(status, "of");
    }

    public OrderStatus pay() { throw notAllowed(status, "pay"); }

    public OrderStatus ship() { throw notAllowed(status, "ship"); }

    public OrderStatus unship() { throw notAllowed(status, "unship"); }

    public OrderStatus deliver(boolean allShipments) { throw notAllowed(status, "deliver"); }

    public OrderStatus cancel() { throw notAllowed(status, "cancel"); }

    public OrderStatus refund(boolean allItems) { throw notAllowed(status, "refund"); }

    private static OrderStatus delivered(boolean all) {
        return all ? OrderStatus.DELIVERED : OrderStatus.PARTIALLY_DELIVERED;
    }

    private static OrderStatus refunded(boolean all) {
        return all ? OrderStatus.REFUNDED : OrderStatus.PARTIALLY_REFUNDED;
    }

    private static BaseException notAllowed(OrderStatus from, String operation) {
        return new BaseException(new ErrorMessage(MessageType.ORDER_TRANSITION_NOT_ALLOWED, from + " -> " + operation));
    }
}
