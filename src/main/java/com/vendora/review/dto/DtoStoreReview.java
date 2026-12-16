package com.vendora.review.dto;

import com.vendora.shared.BaseDto;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class DtoStoreReview extends BaseDto {

    private Long storeId;
    private String reviewerName;
    private Integer deliveryRating;
    private Integer communicationRating;
    private Integer packagingRating;
    private Double averageRating;
    private String commentText;
}
