package com.vendora.insight;

import com.vendora.insight.dto.DtoCustomerAnalytics;

public interface IAnalyticsService {

    DtoCustomerAnalytics getStoreCustomerAnalytics(Long storeId, Long authenticatedUserId);
}
