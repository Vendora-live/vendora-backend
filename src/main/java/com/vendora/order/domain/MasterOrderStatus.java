package com.vendora.order.domain;

import java.util.List;

/** Master order status, computed from its sub-order statuses. Pure function, no entity. */
public final class MasterOrderStatus {

    private MasterOrderStatus() {}

    public static OrderStatus from(List<OrderStatus> subStatuses) {
        List<OrderStatus> active = subStatuses.stream()
                .filter(s -> s != OrderStatus.CANCELLED)
                .toList();

        if (active.isEmpty()) return OrderStatus.CANCELLED;

        OrderStatus first = active.get(0);
        if (active.stream().allMatch(s -> s == first)) return first;

        if (active.contains(OrderStatus.REFUNDED) || active.contains(OrderStatus.PARTIALLY_REFUNDED)) {
            return OrderStatus.PARTIALLY_REFUNDED;
        }
        if (active.contains(OrderStatus.DELIVERED) || active.contains(OrderStatus.PARTIALLY_DELIVERED)) {
            return OrderStatus.PARTIALLY_DELIVERED;
        }
        if (active.contains(OrderStatus.SHIPPED) || active.contains(OrderStatus.PARTIALLY_SHIPPED)) {
            return OrderStatus.PARTIALLY_SHIPPED;
        }
        return OrderStatus.PENDING;
    }
}
