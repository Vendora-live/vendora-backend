package com.vendora.refund.web;

import com.vendora.refund.dto.DtoRefundRequest;
import com.vendora.refund.dto.DtoRejectRefundRequest;
import com.vendora.refund.dto.DtoRefundResponse;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;
import com.vendora.shared.utils.RootEntity;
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
