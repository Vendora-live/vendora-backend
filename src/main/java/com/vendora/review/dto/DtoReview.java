package com.vendora.review.dto;

import com.vendora.shared.BaseDto;
import com.vendora.review.domain.Sentiment;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class DtoReview extends BaseDto {
    private Long productId;
    private String productName;
    private String reviewerName;
    private Integer starRating;
    private String commentText;
    private Sentiment sentiment;
}
