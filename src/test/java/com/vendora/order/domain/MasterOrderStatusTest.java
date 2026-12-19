package com.vendora.order.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.List;
import java.util.stream.Stream;

import static com.vendora.order.domain.OrderStatus.*;
import static org.junit.jupiter.api.Assertions.assertEquals;

class MasterOrderStatusTest {

    static Stream<Arguments> rules() {
        return Stream.of(
                Arguments.of(List.of(PAID, PAID), PAID),                       // rule 2: all equal
                Arguments.of(List.of(PENDING), PENDING),
                Arguments.of(List.of(DELIVERED, DELIVERED), DELIVERED),
                Arguments.of(List.of(CANCELLED, CANCELLED), CANCELLED),        // rule 1
                Arguments.of(List.of(), CANCELLED),
                Arguments.of(List.of(PAID, SHIPPED), PARTIALLY_SHIPPED),       // rule 5
                Arguments.of(List.of(PAID, PARTIALLY_SHIPPED), PARTIALLY_SHIPPED),
                Arguments.of(List.of(SHIPPED, DELIVERED), PARTIALLY_DELIVERED),// rule 4
                Arguments.of(List.of(PAID, PARTIALLY_DELIVERED), PARTIALLY_DELIVERED),
                Arguments.of(List.of(DELIVERED, REFUNDED), PARTIALLY_REFUNDED),// rule 3
                Arguments.of(List.of(PAID, PARTIALLY_REFUNDED), PARTIALLY_REFUNDED),
                Arguments.of(List.of(PAID, PENDING), PENDING),                 // rule 6
                Arguments.of(List.of(REFUNDED, REFUNDED), REFUNDED));
    }

    @ParameterizedTest
    @MethodSource("rules")
    void ruleTable(List<OrderStatus> subs, OrderStatus expected) {
        assertEquals(expected, MasterOrderStatus.from(subs));
    }

    @Test
    void oneCancelledOneDelivered() {
        assertEquals(DELIVERED, MasterOrderStatus.from(List.of(CANCELLED, DELIVERED)));
    }

    @Test
    void allCancelled() {
        assertEquals(CANCELLED, MasterOrderStatus.from(List.of(CANCELLED, CANCELLED, CANCELLED)));
    }

    @Test
    void oneRefundedOneDelivered() {
        assertEquals(PARTIALLY_REFUNDED, MasterOrderStatus.from(List.of(REFUNDED, DELIVERED)));
    }

    @Test
    void partiallyDeliveredAndPaid() {
        assertEquals(PARTIALLY_DELIVERED, MasterOrderStatus.from(List.of(PARTIALLY_DELIVERED, PAID)));
    }

    @Test
    void shippedAndCancelled() {
        assertEquals(SHIPPED, MasterOrderStatus.from(List.of(SHIPPED, CANCELLED)));
    }
}
