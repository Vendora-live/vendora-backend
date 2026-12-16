package com.vendora.store.dto;


import com.vendora.store.domain.CorporateUpdateRequestStatus;
import lombok.Data;

@Data
public class DtoCorporateUpdateReviewRequest {
    private CorporateUpdateRequestStatus status;
    private String adminNote;
}
