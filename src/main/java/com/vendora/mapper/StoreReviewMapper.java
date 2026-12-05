package com.vendora.mapper;

import com.vendora.dto.response.DtoStoreReview;
import com.vendora.entities.StoreReview;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Component;

@Component
public class StoreReviewMapper {

    public DtoStoreReview toDto(StoreReview review) {
        DtoStoreReview dto = new DtoStoreReview();
        BeanUtils.copyProperties(review, dto);
        dto.setStoreId(review.getStore().getId());
        dto.setUserId(review.getUser().getId());
        dto.setUserEmail(maskEmail(review.getUser().getEmail()));
        double avg = (review.getDeliveryRating() + review.getCommunicationRating() + review.getPackagingRating()) / 3.0;
        dto.setAverageRating(Math.round(avg * 10.0) / 10.0);
        return dto;
    }

    private static String maskEmail(String email) {
        if (email == null) return null;
        int at = email.indexOf('@');
        if (at < 1) return "***";
        return email.charAt(0) + "***" + email.substring(at);
    }
}
