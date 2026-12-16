package com.vendora.refund.internal;

import com.vendora.refund.dto.DtoRefundResponse;
import com.vendora.refund.domain.RefundRequest;
import com.vendora.account.ReviewerName;
import org.springframework.stereotype.Component;

@Component
public class RefundRequestMapper {

    public DtoRefundResponse toDto(RefundRequest refundRequest) {
        if (refundRequest == null) return null;

        DtoRefundResponse dto = new DtoRefundResponse();
        dto.setId(refundRequest.getId());
        dto.setCreatedAt(refundRequest.getCreatedAt());
        dto.setUpdatedAt(refundRequest.getUpdatedAt());
        dto.setReason(refundRequest.getReason());
        dto.setStatus(refundRequest.getStatus());
        dto.setRejectionReason(refundRequest.getRejectionReason());
        dto.setRefundAmount(refundRequest.getRefundAmount());

        dto.setOrderItemId(refundRequest.getOrderItem().getId());
        dto.setProductName(refundRequest.getOrderItem().getProduct().getName());

        dto.setSubOrderId(refundRequest.getSubOrder().getId());

        if (refundRequest.getSubOrder().getParentOrder() != null) {
            dto.setMasterOrderId(refundRequest.getSubOrder().getParentOrder().getId());
        }

        if (refundRequest.getSubOrder().getStore() != null) {
            dto.setStoreName(refundRequest.getSubOrder().getStore().getName());
        }

        if (refundRequest.getUser() != null) {
            dto.setCustomerName(ReviewerName.of(refundRequest.getUser()));
        }

        return dto;
    }
}
