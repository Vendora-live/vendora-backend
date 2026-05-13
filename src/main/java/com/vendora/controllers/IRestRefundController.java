package com.vendora.controllers;

import com.vendora.dto.request.DtoRefundRequest;
import com.vendora.dto.request.DtoRejectRefundRequest;
import com.vendora.dto.response.DtoRefundResponse;
import com.vendora.utils.RestPageableEntity;
import com.vendora.utils.RestPageableRequest;
import com.vendora.utils.RootEntity;
import org.springframework.security.core.userdetails.UserDetails;

public interface IRestRefundController {

    // --- INDV ---
    RootEntity<DtoRefundResponse> createRefundRequest(DtoRefundRequest request, UserDetails userDetails);

    RootEntity<RestPageableEntity<DtoRefundResponse>> getMyRefundRequests(UserDetails userDetails, RestPageableRequest request);

    // --- CORP ---
    RootEntity<RestPageableEntity<DtoRefundResponse>> getStoreRefundRequests(Long storeId, UserDetails userDetails, RestPageableRequest request);

    RootEntity<DtoRefundResponse> approveRefund(Long refundId, Long storeId, UserDetails userDetails);

    RootEntity<DtoRefundResponse> rejectRefund(Long refundId, Long storeId, DtoRejectRefundRequest request, UserDetails userDetails);

    // --- ADM ---
    RootEntity<RestPageableEntity<DtoRefundResponse>> getAllRefundRequests(RestPageableRequest request);
}
