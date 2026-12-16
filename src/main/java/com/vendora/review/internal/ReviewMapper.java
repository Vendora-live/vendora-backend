package com.vendora.review.internal;

import com.vendora.review.dto.DtoReview;
import com.vendora.review.domain.Review;
import com.vendora.account.ReviewerName;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Component;

@Component
public class ReviewMapper {

    public DtoReview toDto(Review review) {
        DtoReview dto = new DtoReview();
        BeanUtils.copyProperties(review, dto);
        dto.setProductId(review.getProduct().getId());
        dto.setProductName(review.getProduct().getName());
        dto.setReviewerName(ReviewerName.of(review.getUser()));
        return dto;
    }
}
