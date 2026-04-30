package com.vendora.services;

import com.vendora.dto.response.DtoCustomerAnalytics;

public interface IAnalyticsService {

    DtoCustomerAnalytics getStoreCustomerAnalytics(Long storeId, Long authenticatedUserId);
}
