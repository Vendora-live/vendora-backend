package com.vendora.mapper;

import com.vendora.dto.response.DtoStoreReview;
import com.vendora.entities.StoreReview;
import com.vendora.utils.ReviewerName;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Component;

@Component
public class StoreReviewMapper {

    public DtoStoreReview toDto(StoreReview review) {
        DtoStoreReview dto = new DtoStoreReview();
        BeanUtils.copyProperties(review, dto);
        dto.setStoreId(review.getStore().getId());
        dto.setUserId(review.getUser().getId());
        dto.setReviewerName(ReviewerName.fromEmail(review.getUser().getEmail()));
        double avg = (review.getDeliveryRating() + review.getCommunicationRating() + review.getPackagingRating()) / 3.0;
        dto.setAverageRating(Math.round(avg * 10.0) / 10.0);
        return dto;
    }
}
