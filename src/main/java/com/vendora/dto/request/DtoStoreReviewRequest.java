package com.vendora.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class DtoStoreReviewRequest {

    @NotNull
    private Long storeId;

    @NotNull
    @Min(1)
    @Max(5)
    private Integer deliveryRating;

    @NotNull
    @Min(1)
    @Max(5)
    private Integer communicationRating;

    @NotNull
    @Min(1)
    @Max(5)
    private Integer packagingRating;

    private String commentText;
}
