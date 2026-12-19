package com.vendora.order.domain;

import com.vendora.shared.exception.BaseException;
import com.vendora.shared.exception.MessageType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.vendora.order.domain.OrderStatus.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SubOrderStateTest {

    enum Op { PAY, SHIP, UNSHIP, DELIVER_ALL, DELIVER_PARTIAL, CANCEL, REFUND_ALL, REFUND_PARTIAL }

    /** The whole table: state -> operation -> result. Missing = not allowed. */
    private static final Map<OrderStatus, Map<Op, OrderStatus>> ALLOWED = Map.of(
            PENDING, Map.of(Op.PAY, PAID, Op.CANCEL, CANCELLED),
            PAID, Map.of(Op.SHIP, SHIPPED, Op.CANCEL, CANCELLED),
            SHIPPED, Map.of(Op.UNSHIP, PAID, Op.DELIVER_ALL, DELIVERED, Op.DELIVER_PARTIAL, PARTIALLY_DELIVERED),
            PARTIALLY_DELIVERED, Map.of(Op.DELIVER_ALL, DELIVERED, Op.DELIVER_PARTIAL, PARTIALLY_DELIVERED),
            DELIVERED, Map.of(Op.REFUND_ALL, REFUNDED, Op.REFUND_PARTIAL, PARTIALLY_REFUNDED),
            PARTIALLY_REFUNDED, Map.of(Op.REFUND_ALL, REFUNDED, Op.REFUND_PARTIAL, PARTIALLY_REFUNDED),
            REFUNDED, Map.of(),
            CANCELLED, Map.of());

    static List<Object[]> cells() {
        List<Object[]> cells = new ArrayList<>();
        for (OrderStatus state : ALLOWED.keySet()) {
            for (Op op : Op.values()) {
                cells.add(new Object[]{state, op, ALLOWED.get(state).get(op)});
            }
        }
        return cells;
    }

    private static OrderStatus apply(SubOrderState s, Op op) {
        return switch (op) {
            case PAY -> s.pay();
            case SHIP -> s.ship();
            case UNSHIP -> s.unship();
            case DELIVER_ALL -> s.deliver(true);
            case DELIVER_PARTIAL -> s.deliver(false);
            case CANCEL -> s.cancel();
            case REFUND_ALL -> s.refund(true);
            case REFUND_PARTIAL -> s.refund(false);
        };
    }

    @ParameterizedTest(name = "{0} {1} -> {2}")
    @MethodSource("cells")
    void transitionTable(OrderStatus from, Op op, OrderStatus expected) {
        SubOrderState state = SubOrderState.of(from);
        if (expected != null) {
            assertEquals(expected, apply(state, op));
        } else {
            BaseException ex = assertThrows(BaseException.class, () -> apply(state, op));
            assertEquals(MessageType.ORDER_TRANSITION_NOT_ALLOWED, ex.getMessageType());
        }
    }

    @Test
    void partiallyShippedIsMasterOnly() {
        BaseException ex = assertThrows(BaseException.class, () -> SubOrderState.of(PARTIALLY_SHIPPED));
        assertEquals(MessageType.ORDER_TRANSITION_NOT_ALLOWED, ex.getMessageType());
    }
}
