package com.vendora.review.internal;

import com.vendora.review.dto.DtoStoreReview;
import com.vendora.review.domain.StoreReview;
import com.vendora.account.ReviewerName;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Component;

@Component
public class StoreReviewMapper {

    public DtoStoreReview toDto(StoreReview review) {
        DtoStoreReview dto = new DtoStoreReview();
        BeanUtils.copyProperties(review, dto);
        dto.setStoreId(review.getStore().getId());
        dto.setReviewerName(ReviewerName.of(review.getUser()));
        double avg = (review.getDeliveryRating() + review.getCommunicationRating() + review.getPackagingRating()) / 3.0;
        dto.setAverageRating(Math.round(avg * 10.0) / 10.0);
        return dto;
    }
}
