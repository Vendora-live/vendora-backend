package com.vendora.dto.request;


import com.vendora.enums.CorporateUpdateRequestStatus;
import lombok.Data;

@Data
public class DtoCorporateUpdateReviewRequest {
    private CorporateUpdateRequestStatus status;
    private String adminNote;
}
