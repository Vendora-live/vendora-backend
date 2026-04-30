package com.vendora.controllers;

import com.vendora.dto.response.DtoCustomerAnalytics;
import com.vendora.utils.RootEntity;
import org.springframework.security.core.userdetails.UserDetails;

public interface IRestAnalyticsController {
    RootEntity<DtoCustomerAnalytics> getStoreCustomerAnalytics(Long storeId, UserDetails userDetails);
}
