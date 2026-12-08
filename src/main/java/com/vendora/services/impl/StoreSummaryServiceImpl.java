package com.vendora.services.impl;

import com.vendora.dto.response.DtoStoreSummary;
import com.vendora.enums.OrderStatus;
import com.vendora.enums.RefundRequestStatus;
import com.vendora.repositories.OrderRepository;
import com.vendora.repositories.ProductQuestionRepository;
import com.vendora.repositories.ProductRepository;
import com.vendora.repositories.RefundRequestRepository;
import com.vendora.services.IStoreSummaryService;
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
