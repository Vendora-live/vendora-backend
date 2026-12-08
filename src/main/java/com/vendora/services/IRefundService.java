package com.vendora.services;

import com.vendora.dto.request.DtoRefundRequest;
import com.vendora.dto.request.DtoRejectRefundRequest;
import com.vendora.dto.response.DtoRefundResponse;
import com.vendora.utils.RestPageableEntity;
import com.vendora.utils.RestPageableRequest;

public interface IRefundService {

    DtoRefundResponse createRefundRequest(DtoRefundRequest request, Long userId);

    RestPageableEntity<DtoRefundResponse> getMyRefundRequests(Long userId, RestPageableRequest request);

    RestPageableEntity<DtoRefundResponse> getRefundRequestsByStore(Long storeId, Long userId, RestPageableRequest request);

    DtoRefundResponse approveRefund(Long refundId, Long storeId, Long userId);

    DtoRefundResponse rejectRefund(Long refundId, DtoRejectRefundRequest request, Long storeId, Long userId);

    RestPageableEntity<DtoRefundResponse> getAllRefundRequests(RestPageableRequest request);
}
