package com.vendora.refund;

import com.vendora.refund.domain.RefundRequest;
import com.vendora.refund.domain.RefundRequestStatus;
import com.vendora.refund.dto.DtoRefundRequest;
import com.vendora.refund.dto.DtoRejectRefundRequest;
import com.vendora.refund.dto.DtoRefundResponse;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;

import java.util.Optional;

public interface IRefundService {

    DtoRefundResponse createRefundRequest(DtoRefundRequest request, Long userId);

    RestPageableEntity<DtoRefundResponse> getMyRefundRequests(Long userId, RestPageableRequest request);

    RestPageableEntity<DtoRefundResponse> getRefundRequestsByStore(Long storeId, Long userId, RestPageableRequest request);

    DtoRefundResponse approveRefund(Long refundId, Long storeId, Long userId);

    DtoRefundResponse rejectRefund(Long refundId, DtoRejectRefundRequest request, Long storeId, Long userId);

    RestPageableEntity<DtoRefundResponse> getAllRefundRequests(RestPageableRequest request);

    long countByStoreIdAndStatus(Long storeId, RefundRequestStatus status);

    /** Empty when the request no longer exists. */
    Optional<RefundRequest> findEntityById(Long refundId);

    /** Empty when the request no longer exists. */
    Optional<Long> findBuyerId(Long refundId);

    /** Empty when the request no longer exists. */
    Optional<Long> findMasterOrderId(Long refundId);
}
