package com.vendora.shipping.internal;

import com.vendora.order.domain.Order;
import com.vendora.shipping.domain.Shipment;
import com.vendora.account.domain.User;
import com.vendora.order.domain.OrderStatus;
import com.vendora.shipping.domain.ShipmentStatus;
import com.vendora.order.internal.OrderRepository;
import com.vendora.account.internal.UserRepository;
import com.vendora.notification.IEmailService;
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
    @Mock OrderRepository orderRepository;
    @Mock UserRepository userRepository;
    @Mock IEmailService emailService;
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
        sub.setStatus(OrderStatus.SHIPPED);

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
        when(shipmentRepository.findByOrderId(2L)).thenReturn(Optional.of(shipment));
        when(shipmentRepository.save(shipment)).thenReturn(shipment);

        shipmentService.updateStatusByAdmin(5L, ShipmentStatus.DELIVERED);

        assertEquals(OrderStatus.DELIVERED, sub.getStatus());
        assertNotNull(sub.getDeliveredAt());
        assertTrue(sub.getDeliveredAt().isBefore(LocalDateTime.now().plusSeconds(1)));
        assertEquals(OrderStatus.DELIVERED, master.getStatus());
    }
}
