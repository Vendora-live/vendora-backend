package com.vendora.dto.response;

import com.vendora.dto.BaseDto;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class DtoStoreReview extends BaseDto {

    private Long storeId;
    private Long userId;
    private String reviewerName;
    private Integer deliveryRating;
    private Integer communicationRating;
    private Integer packagingRating;
    private Double averageRating;
    private String commentText;
}
