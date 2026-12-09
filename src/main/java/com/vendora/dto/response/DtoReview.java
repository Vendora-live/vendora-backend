package com.vendora.dto.response;

import com.vendora.dto.BaseDto;
import com.vendora.enums.Sentiment;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class DtoReview extends BaseDto {
    private Long productId;
    private String productName;
    private Long userId;
    private String reviewerName;
    private Integer starRating;
    private String commentText;
    private Sentiment sentiment;
}
