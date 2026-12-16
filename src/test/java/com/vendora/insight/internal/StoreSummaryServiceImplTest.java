package com.vendora.insight.internal;

import com.vendora.insight.dto.DtoStoreSummary;
import com.vendora.order.domain.OrderStatus;
import com.vendora.refund.domain.RefundRequestStatus;
import com.vendora.catalog.internal.ProductQuestionRepository;
import com.vendora.catalog.internal.ProductRepository;
import com.vendora.order.internal.OrderRepository;
import com.vendora.refund.internal.RefundRequestRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class StoreSummaryServiceImplTest {

    @Mock OrderRepository orderRepository;
    @Mock RefundRequestRepository refundRequestRepository;
    @Mock ProductQuestionRepository productQuestionRepository;
    @Mock ProductRepository productRepository;
    @InjectMocks StoreSummaryServiceImpl service;

    @Test
    void passes_threshold_and_excluded_statuses_and_maps_counts() {
        when(orderRepository.countByStoreIdAndParentOrderIsNotNullAndStatus(1L, OrderStatus.PAID)).thenReturn(4L);
        when(refundRequestRepository.countByStoreIdAndStatus(1L, RefundRequestStatus.PENDING)).thenReturn(2L);
        when(productQuestionRepository.countByProductStoreIdAndAnswerTextIsNull(1L)).thenReturn(3L);
        when(productRepository.countByStoreIdAndStockQuantityLessThanEqual(1L, 5)).thenReturn(7L);
        when(orderRepository.sumSubOrderTotalsSince(eq(1L), any(LocalDateTime.class), anyCollection()))
                .thenReturn(new BigDecimal("12.50"));

        DtoStoreSummary s = service.getSummary(1L);

        assertEquals(4, s.getToShip());
        assertEquals(2, s.getPendingRefunds());
        assertEquals(3, s.getUnansweredQuestions());
        assertEquals(7, s.getLowStock());
        assertEquals(new BigDecimal("12.50"), s.getTodaySales());

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Collection<OrderStatus>> excluded = ArgumentCaptor.forClass(Collection.class);
        verify(orderRepository).sumSubOrderTotalsSince(eq(1L), any(), excluded.capture());
        assertEquals(Set.of(OrderStatus.PENDING, OrderStatus.CANCELLED, OrderStatus.REFUNDED),
                Set.copyOf(excluded.getValue()));
    }

    @Test
    void null_sum_becomes_zero() {
        when(orderRepository.sumSubOrderTotalsSince(eq(1L), any(), anyCollection())).thenReturn(null);

        assertEquals(BigDecimal.ZERO, service.getSummary(1L).getTodaySales());
    }
}
