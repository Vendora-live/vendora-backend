package com.vendora.order.domain;

import org.springframework.test.util.ReflectionTestUtils;

/** Test-only: put an order into any status (production code goes through the state methods). */
public final class OrderTestStates {

    private OrderTestStates() {}

    public static Order withStatus(Order order, OrderStatus status) {
        ReflectionTestUtils.setField(order, "status", status);
        return order;
    }
}
