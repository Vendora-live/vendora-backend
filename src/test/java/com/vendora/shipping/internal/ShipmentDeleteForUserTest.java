package com.vendora.shipping.internal;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class ShipmentDeleteForUserTest {

    @Mock ShipmentRepository shipmentRepository;

    @InjectMocks ShipmentServiceImpl shipmentService;

    @Test
    void removes_the_shipments_of_the_users_orders() {
        shipmentService.deleteForUser(9L);

        verify(shipmentRepository).deleteAllByUserId(9L);
    }
}
