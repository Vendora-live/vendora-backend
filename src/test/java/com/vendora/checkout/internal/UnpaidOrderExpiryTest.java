package com.vendora.checkout.internal;

import com.vendora.checkout.CheckoutFacade;
import com.vendora.order.IOrderService;
import com.vendora.order.domain.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UnpaidOrderExpiryTest {

    @Mock CheckoutFacade checkoutFacade;
    @Mock IOrderService orderService;
    @InjectMocks UnpaidOrderExpiry expiry;

    private Order order(Long id) {
        Order o = new Order();
        o.setId(id);
        return o;
    }

    @Test
    void every_stale_pending_master_order_goes_through_the_facade() {
        when(orderService.findUnpaidMasterOrdersBefore(any())).thenReturn(List.of(order(1L), order(2L)));

        expiry.expireUnpaidOrders();

        verify(checkoutFacade).expireIfUnpaid(1L);
        verify(checkoutFacade).expireIfUnpaid(2L);
    }

    @Test
    void one_failing_order_does_not_stop_the_sweep() {
        when(orderService.findUnpaidMasterOrdersBefore(any())).thenReturn(List.of(order(1L), order(2L)));
        when(checkoutFacade.expireIfUnpaid(1L)).thenThrow(new IllegalStateException("db down"));

        expiry.expireUnpaidOrders();

        verify(checkoutFacade).expireIfUnpaid(2L);
    }
}
