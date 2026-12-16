package com.vendora.insight.internal;

import com.vendora.insight.dto.DtoStoreSummary;
import com.vendora.order.domain.OrderStatus;
import com.vendora.refund.domain.RefundRequestStatus;
import com.vendora.order.internal.OrderRepository;
import com.vendora.catalog.internal.ProductQuestionRepository;
import com.vendora.catalog.internal.ProductRepository;
import com.vendora.refund.internal.RefundRequestRepository;
import com.vendora.insight.IStoreSummaryService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Service
@RequiredArgsConstructor
public class StoreSummaryServiceImpl implements IStoreSummaryService {

    private static final List<OrderStatus> NOT_SALES =
            List.of(OrderStatus.PENDING, OrderStatus.CANCELLED, OrderStatus.REFUNDED);

    private final OrderRepository orderRepository;
    private final RefundRequestRepository refundRequestRepository;
    private final ProductQuestionRepository productQuestionRepository;
    private final ProductRepository productRepository;

    @Override
    @Transactional(readOnly = true)
    public DtoStoreSummary getSummary(Long storeId) {
        BigDecimal sales = orderRepository.sumSubOrderTotalsSince(
                storeId, LocalDate.now().atStartOfDay(), NOT_SALES);
        return new DtoStoreSummary(
                orderRepository.countByStoreIdAndParentOrderIsNotNullAndStatus(storeId, OrderStatus.PAID),
                refundRequestRepository.countByStoreIdAndStatus(storeId, RefundRequestStatus.PENDING),
                productQuestionRepository.countByProductStoreIdAndAnswerTextIsNull(storeId),
                productRepository.countByStoreIdAndStockQuantityLessThanEqual(storeId, LOW_STOCK_THRESHOLD),
                sales == null ? BigDecimal.ZERO : sales);
    }
}
