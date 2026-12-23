package com.vendora.shipping.internal;

import com.vendora.order.domain.OrderTestStates;
import com.vendora.order.domain.Order;
import com.vendora.shipping.domain.Shipment;
import com.vendora.account.domain.User;
import com.vendora.order.domain.OrderStatus;
import com.vendora.shipping.domain.ShipmentStatus;
import com.vendora.order.IOrderService;
import com.vendora.account.IUserService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ShipmentServiceImplTest {

    @Mock ShipmentRepository shipmentRepository;
    @Mock IOrderService orderService;
    @Mock IUserService userService;
    @Mock org.springframework.context.ApplicationEventPublisher events;
    @Mock ShipmentMapper shipmentMapper;

    @InjectMocks ShipmentServiceImpl shipmentService;

    @Test
    void deliveredAt_is_set_when_shipment_is_delivered() {
        User buyer = new User();
        buyer.setId(1L);
        buyer.setEmail("buyer@test.com");

        Order sub = new Order();
        sub.setId(2L);
        sub.setUser(buyer);
        OrderTestStates.withStatus(sub, OrderStatus.SHIPPED);

        Order master = new Order();
        master.setId(1L);
        master.setSubOrders(new ArrayList<>());
        master.getSubOrders().add(sub);
        sub.setParentOrder(master);

        Shipment shipment = new Shipment();
        shipment.setId(5L);
        shipment.setOrder(sub);
        shipment.setStatus(ShipmentStatus.IN_TRANSIT);

        when(shipmentRepository.findById(5L)).thenReturn(Optional.of(shipment));
        when(shipmentRepository.findAllByOrderId(2L)).thenReturn(java.util.List.of(shipment));
        when(shipmentRepository.save(shipment)).thenReturn(shipment);

        shipmentService.updateStatusByAdmin(5L, ShipmentStatus.DELIVERED);

        assertEquals(OrderStatus.DELIVERED, sub.getStatus());
        assertNotNull(sub.getDeliveredAt());
        assertTrue(sub.getDeliveredAt().isBefore(LocalDateTime.now().plusSeconds(1)));
        assertEquals(OrderStatus.DELIVERED, master.getStatus());
        org.mockito.Mockito.verify(events).publishEvent(org.mockito.ArgumentMatchers.argThat(
                (com.vendora.order.SubOrderStatusChanged e) -> e.subOrderId().equals(2L) && e.masterOrderId().equals(1L)
                        && e.from() == OrderStatus.SHIPPED && e.to() == OrderStatus.DELIVERED));
    }

    private Order subOrder(Long id, Order master, OrderStatus status, User buyer) {
        Order sub = new Order();
        sub.setId(id);
        sub.setUser(buyer);
        sub.setParentOrder(master);
        master.getSubOrders().add(sub);
        return OrderTestStates.withStatus(sub, status);
    }

    @Test
    void creating_a_shipment_ships_the_sub_order_and_master_becomes_partially_shipped() {
        User seller = new User();
        seller.setId(9L);
        User buyer = new User();
        buyer.setId(1L);
        buyer.setEmail("buyer@test.com");
        com.vendora.store.domain.Store store = new com.vendora.store.domain.Store();
        store.setOwner(seller);

        Order master = new Order();
        master.setId(1L);
        Order sub = subOrder(2L, master, OrderStatus.PAID, buyer);
        sub.setStore(store);
        subOrder(3L, master, OrderStatus.PAID, buyer);

        com.vendora.shipping.dto.DtoShipmentRequest request = new com.vendora.shipping.dto.DtoShipmentRequest();
        request.setChildOrderId(2L);
        request.setWarehouse("W1");
        request.setMode("STANDARD");
        when(orderService.findEntityOrderById(2L)).thenReturn(sub);
        when(shipmentRepository.save(org.mockito.ArgumentMatchers.any(Shipment.class))).thenAnswer(i -> i.getArgument(0));

        shipmentService.initiateShipment(request, 9L);

        assertEquals(OrderStatus.SHIPPED, sub.getStatus());
        assertEquals(OrderStatus.PARTIALLY_SHIPPED, master.getStatus());
        org.mockito.Mockito.verify(events).publishEvent(org.mockito.ArgumentMatchers.argThat(
                (com.vendora.order.SubOrderStatusChanged e) -> e.subOrderId().equals(2L) && e.masterOrderId().equals(1L)
                        && e.from() == OrderStatus.PAID && e.to() == OrderStatus.SHIPPED));
    }

    @Test
    void cancelling_the_last_shipment_returns_the_sub_order_to_paid() {
        User buyer = new User();
        buyer.setId(1L);
        Order master = new Order();
        master.setId(1L);
        Order sub = subOrder(2L, master, OrderStatus.SHIPPED, buyer);
        subOrder(3L, master, OrderStatus.SHIPPED, buyer);

        Shipment shipment = new Shipment();
        shipment.setId(5L);
        shipment.setOrder(sub);
        shipment.setStatus(ShipmentStatus.PENDING);

        when(shipmentRepository.findById(5L)).thenReturn(Optional.of(shipment));
        when(shipmentRepository.save(shipment)).thenReturn(shipment);
        when(shipmentRepository.findAllByOrderId(2L)).thenReturn(java.util.List.of(shipment));

        shipmentService.cancelShipment(5L);

        assertEquals(OrderStatus.PAID, sub.getStatus());
        assertEquals(OrderStatus.PARTIALLY_SHIPPED, master.getStatus());
        org.mockito.Mockito.verify(events).publishEvent(org.mockito.ArgumentMatchers.argThat(
                (com.vendora.order.SubOrderStatusChanged e) -> e.subOrderId().equals(2L) && e.masterOrderId().equals(1L)
                        && e.from() == OrderStatus.SHIPPED && e.to() == OrderStatus.PAID));
    }

    @Test
    void a_cancelled_shipment_does_not_block_delivery_of_the_sub_order() {
        User buyer = new User();
        buyer.setId(1L);
        buyer.setEmail("buyer@test.com");
        Order master = new Order();
        master.setId(1L);
        master.setSubOrders(new ArrayList<>());
        Order sub = subOrder(2L, master, OrderStatus.SHIPPED, buyer);

        Shipment cancelled = new Shipment();
        cancelled.setId(4L);
        cancelled.setOrder(sub);
        cancelled.setStatus(ShipmentStatus.CANCELLED);
        Shipment current = new Shipment();
        current.setId(5L);
        current.setOrder(sub);
        current.setStatus(ShipmentStatus.IN_TRANSIT);

        when(shipmentRepository.findById(5L)).thenReturn(Optional.of(current));
        when(shipmentRepository.findAllByOrderId(2L)).thenReturn(java.util.List.of(cancelled, current));
        when(shipmentRepository.save(current)).thenReturn(current);

        shipmentService.updateStatusByAdmin(5L, ShipmentStatus.DELIVERED);

        assertEquals(OrderStatus.DELIVERED, sub.getStatus());
        assertNotNull(sub.getDeliveredAt());
    }
}
