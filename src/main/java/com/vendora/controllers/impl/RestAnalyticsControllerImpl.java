package com.vendora.controllers.impl;

import com.vendora.controllers.IRestAnalyticsController;
import com.vendora.controllers.RestBaseController;
import com.vendora.dto.response.DtoCustomerAnalytics;
import com.vendora.entities.User;
import com.vendora.services.IAnalyticsService;
import com.vendora.utils.RootEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/analytics")
@RequiredArgsConstructor
public class RestAnalyticsControllerImpl extends RestBaseController implements IRestAnalyticsController {

    private final IAnalyticsService analyticsService;

    @GetMapping("/store/{storeId}/customers")
    @PreAuthorize("hasAnyRole('CORPORATE', 'ADMIN')")
    @Override
    public RootEntity<DtoCustomerAnalytics> getStoreCustomerAnalytics(@PathVariable Long storeId, @AuthenticationPrincipal UserDetails userDetails) {
        Long userId = ((User) userDetails).getId();
        return ok(analyticsService.getStoreCustomerAnalytics(storeId, userId));
    }
}
