package com.vendora.insight.web;

import com.vendora.insight.dto.DtoCustomerAnalytics;
import com.vendora.shared.utils.RootEntity;
import org.springframework.security.core.userdetails.UserDetails;

public interface IRestAnalyticsController {
    RootEntity<DtoCustomerAnalytics> getStoreCustomerAnalytics(Long storeId, UserDetails userDetails);
}
