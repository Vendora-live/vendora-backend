package com.vendora.insight.internal;

import com.vendora.insight.dto.DtoStoreSummary;
import com.vendora.order.domain.OrderStatus;
import com.vendora.refund.domain.RefundRequestStatus;
import com.vendora.order.IOrderService;
import com.vendora.catalog.IProductQuestionService;
import com.vendora.catalog.IProductService;
import com.vendora.refund.IRefundService;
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

    private final IOrderService orderService;
    private final IRefundService refundService;
    private final IProductQuestionService productQuestionService;
    private final IProductService productService;

    @Override
    @Transactional(readOnly = true)
    public DtoStoreSummary getSummary(Long storeId) {
        BigDecimal sales = orderService.sumSubOrderTotalsSince(
                storeId, LocalDate.now().atStartOfDay(), NOT_SALES);
        return new DtoStoreSummary(
                orderService.countSubOrdersByStatus(storeId, OrderStatus.PAID),
                refundService.countByStoreIdAndStatus(storeId, RefundRequestStatus.PENDING),
                productQuestionService.countUnansweredByStoreId(storeId),
                productService.countByStoreIdAndStockAtMost(storeId, LOW_STOCK_THRESHOLD),
                sales == null ? BigDecimal.ZERO : sales);
    }
}
