package com.vendora.payment.internal;

import com.vendora.payment.PaymentProviderException;
import com.vendora.payment.RefundOutcome;
import com.vendora.payment.domain.PaymentProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ResilientGatewayTest {

    private static final PaymentProviderException DOWN = PaymentProviderException.unavailable(PaymentProvider.STRIPE, null);
    private static final PaymentProviderException REFUSED = PaymentProviderException.refused(PaymentProvider.STRIPE, null);
    private static final RefundCommand REFUND = new RefundCommand("pi_1", BigDecimal.TEN, "refund-1-1");

    private final PaymentGateway provider = mock(PaymentGateway.class);
    private ResilientGateway gateway;

    @BeforeEach
    void setUp() {
        when(provider.provider()).thenReturn(PaymentProvider.STRIPE);
        gateway = new ResilientGateway(provider);
    }

    @Test
    void after_repeated_outages_the_provider_is_not_called_any_more() {
        when(provider.start(any())).thenThrow(DOWN);
        for (int i = 0; i < 8; i++) {
            PaymentProviderException e = assertThrows(PaymentProviderException.class, () -> gateway.start(null));
            assertTrue(e.isOutage());
        }
        verify(provider, times(5)).start(any());

        assertEquals(RefundOutcome.Result.UNKNOWN, gateway.refund(REFUND).result());
        verify(provider, never()).refund(any());
    }

    @Test
    void refunds_without_an_answer_open_the_circuit_too() {
        when(provider.refund(any())).thenReturn(RefundOutcome.unknown("timeout"));
        for (int i = 0; i < 8; i++) {
            gateway.refund(REFUND);
        }
        verify(provider, times(5)).refund(any());
    }

    @Test
    void refusals_do_not_open_the_circuit() {
        when(provider.start(any())).thenThrow(REFUSED);
        for (int i = 0; i < 12; i++) {
            assertThrows(PaymentProviderException.class, () -> gateway.start(null));
        }
        verify(provider, times(12)).start(any());
    }

    @Test
    void only_reading_is_tried_again() {
        when(provider.fetch("pi_1")).thenThrow(DOWN).thenReturn(ProviderPayment.closed("pi_1"));
        assertEquals(ProviderPayment.Status.CLOSED, gateway.fetch("pi_1").status());
        verify(provider, times(2)).fetch("pi_1");

        when(provider.start(any())).thenThrow(DOWN);
        assertThrows(PaymentProviderException.class, () -> gateway.start(null));
        verify(provider, times(1)).start(any());
    }
}
