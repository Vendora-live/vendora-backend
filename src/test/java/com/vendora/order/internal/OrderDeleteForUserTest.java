package com.vendora.order.internal;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.Mockito.inOrder;

@ExtendWith(MockitoExtension.class)
class OrderDeleteForUserTest {

    @Mock OrderRepository orderRepository;

    @InjectMocks OrderServiceImpl orderService;

    @Test
    void removes_items_then_sub_orders_then_orders_of_the_user() {
        orderService.deleteForUser(9L);

        InOrder order = inOrder(orderRepository);
        order.verify(orderRepository).deleteOrderItemsByUserId(9L);
        order.verify(orderRepository).deleteSubOrdersByUserId(9L);
        order.verify(orderRepository).deleteAllByUserId(9L);
    }
}
