package com.vendora.payment.internal;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class PaymentDeleteForUserTest {

    @Mock PaymentRepository paymentRepository;

    @InjectMocks PaymentServiceImpl paymentService;

    @Test
    void removes_the_payments_of_the_users_orders() {
        paymentService.deleteForUser(9L);

        verify(paymentRepository).deleteAllByUserId(9L);
    }
}
