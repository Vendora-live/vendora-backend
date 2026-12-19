package com.vendora.order.domain;

import com.vendora.shared.exception.BaseException;
import com.vendora.shared.exception.MessageType;
import org.junit.jupiter.api.Test;

import static com.vendora.order.domain.OrderStatus.*;
import static com.vendora.order.domain.OrderTestStates.withStatus;
import static org.junit.jupiter.api.Assertions.*;

class OrderTest {

    private Order master() {
        return new Order();
    }

    private Order sub(Order master, OrderStatus status) {
        Order sub = withStatus(new Order(), status);
        sub.setParentOrder(master);
        master.getSubOrders().add(sub);
        return sub;
    }

    @Test
    void newOrderIsPending() {
        assertEquals(PENDING, new Order().getStatus());
    }

    @Test
    void payingOneSubOrderRecomputesMaster() {
        Order m = master();
        Order a = sub(m, PENDING);
        sub(m, PENDING);

        a.markPaid();

        assertEquals(PAID, a.getStatus());
        assertEquals(PENDING, m.getStatus()); // PAID + PENDING -> rule 6
    }

    @Test
    void payingAllSubOrdersMakesMasterPaid() {
        Order m = master();
        Order a = sub(m, PENDING);
        Order b = sub(m, PENDING);

        a.markPaid();
        b.markPaid();

        assertEquals(PAID, m.getStatus());
    }

    @Test
    void shippingOneSubOrderMakesMasterPartiallyShipped() {
        Order m = master();
        Order a = sub(m, PAID);
        sub(m, PAID);

        a.markShipped();

        assertEquals(SHIPPED, a.getStatus());
        assertEquals(PARTIALLY_SHIPPED, m.getStatus());
    }

    @Test
    void unshipReturnsSubOrderToPaid() {
        Order m = master();
        Order a = sub(m, SHIPPED);
        sub(m, SHIPPED);

        a.markShipmentsCancelled();

        assertEquals(PAID, a.getStatus());
        assertEquals(PARTIALLY_SHIPPED, m.getStatus());
    }

    @Test
    void partialDeliveryDoesNotSetDeliveredAt() {
        Order m = master();
        Order a = sub(m, SHIPPED);

        a.markDelivered(false);

        assertEquals(PARTIALLY_DELIVERED, a.getStatus());
        assertNull(a.getDeliveredAt());
        assertEquals(PARTIALLY_DELIVERED, m.getStatus());
    }

    @Test
    void fullDeliverySetsDeliveredAt() {
        Order m = master();
        Order a = sub(m, SHIPPED);

        a.markDelivered(true);

        assertEquals(DELIVERED, a.getStatus());
        assertNotNull(a.getDeliveredAt());
        assertEquals(DELIVERED, m.getStatus());
    }

    @Test
    void refundRecomputesMaster() {
        Order m = master();
        Order a = sub(m, DELIVERED);
        sub(m, DELIVERED);

        a.markRefunded(true);

        assertEquals(REFUNDED, a.getStatus());
        assertEquals(PARTIALLY_REFUNDED, m.getStatus());
    }

    @Test
    void cancellingAllSubOrdersCancelsMaster() {
        Order m = master();
        Order a = sub(m, PENDING);
        Order b = sub(m, PENDING);

        a.cancel();
        b.cancel();

        assertEquals(CANCELLED, m.getStatus());
    }

    @Test
    void orderWithoutSubOrdersAppliesStateToItself() {
        Order legacy = master();

        legacy.markPaid();

        assertEquals(PAID, legacy.getStatus());
    }

    @Test
    void forbiddenTransitionThrows() {
        Order a = sub(master(), PENDING);

        BaseException ex = assertThrows(BaseException.class, () -> a.markShipped());
        assertEquals(MessageType.ORDER_TRANSITION_NOT_ALLOWED, ex.getMessageType());
        assertEquals(PENDING, a.getStatus());
    }

    @Test
    void masterWithSubOrdersRejectsDirectTransitions() {
        Order m = master();
        sub(m, PENDING);

        assertThrows(IllegalStateException.class, m::markPaid);
        assertThrows(IllegalStateException.class, m::cancel);
    }
}
