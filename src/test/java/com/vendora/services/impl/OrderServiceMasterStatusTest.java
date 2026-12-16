package com.vendora.services.impl;

import com.vendora.entities.Order;
import com.vendora.enums.OrderStatus;
import com.vendora.repositories.OrderRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;

/** Master order status is computed from its sub-orders (package-visible until MasterOrderStatus in 5.3). */
@ExtendWith(MockitoExtension.class)
class OrderServiceMasterStatusTest {

    @Mock OrderRepository orderRepository;

    @InjectMocks OrderServiceImpl orderService;

    private Order masterOrder;
    private Order subOrder1;
    private Order subOrder2;

    @BeforeEach
    void setUp() {
        masterOrder = new Order();
        masterOrder.setId(100L);
        masterOrder.setStatus(OrderStatus.PENDING);
        masterOrder.setSubOrders(new ArrayList<>());

        subOrder1 = subOrder(1L, OrderStatus.PAID);
        subOrder2 = subOrder(2L, OrderStatus.PENDING);
    }

    private Order subOrder(Long id, OrderStatus status) {
        Order sub = new Order();
        sub.setId(id);
        sub.setStatus(status);
        sub.setParentOrder(masterOrder);
        masterOrder.getSubOrders().add(sub);
        return sub;
    }

    private Order savedMaster() {
        ArgumentCaptor<Order> captor = ArgumentCaptor.forClass(Order.class);
        verify(orderRepository, atLeastOnce()).save(captor.capture());
        return captor.getAllValues().stream()
                .filter(o -> o.getId().equals(masterOrder.getId()))
                .findFirst()
                .orElseThrow();
    }

    @Test
    void masterOrder_status_becomes_PAID_when_all_subOrders_are_PAID() {
        subOrder1.setStatus(OrderStatus.PAID);
        subOrder2.setStatus(OrderStatus.PAID);

        orderService.updateMasterOrderStatus(masterOrder);

        assertEquals(OrderStatus.PAID, savedMaster().getStatus());
    }

    @Test
    void masterOrder_status_becomes_PARTIALLY_SHIPPED_when_one_subOrder_shipped() {
        subOrder1.setStatus(OrderStatus.PAID);
        subOrder2.setStatus(OrderStatus.SHIPPED);

        orderService.updateMasterOrderStatus(masterOrder);

        assertEquals(OrderStatus.PARTIALLY_SHIPPED, savedMaster().getStatus());
    }

    @Test
    void masterOrder_status_becomes_DELIVERED_when_all_subOrders_delivered() {
        subOrder1.setStatus(OrderStatus.DELIVERED);
        subOrder1.setDeliveredAt(LocalDateTime.now().minusHours(1));
        subOrder2.setStatus(OrderStatus.DELIVERED);

        orderService.updateMasterOrderStatus(masterOrder);

        assertEquals(OrderStatus.DELIVERED, savedMaster().getStatus());
    }

    @Test
    void masterOrder_status_becomes_CANCELLED_when_all_subOrders_cancelled() {
        subOrder1.setStatus(OrderStatus.CANCELLED);
        subOrder2.setStatus(OrderStatus.CANCELLED);

        orderService.updateMasterOrderStatus(masterOrder);

        assertEquals(OrderStatus.CANCELLED, savedMaster().getStatus());
    }

    @Test
    void masterOrder_status_becomes_PARTIALLY_DELIVERED_when_one_subOrder_delivered() {
        subOrder1.setStatus(OrderStatus.SHIPPED);
        subOrder2.setStatus(OrderStatus.DELIVERED);

        orderService.updateMasterOrderStatus(masterOrder);

        assertEquals(OrderStatus.PARTIALLY_DELIVERED, savedMaster().getStatus());
    }
}
