package com.vendora.mapper;

import com.vendora.dto.response.DtoReview;
import com.vendora.entities.Review;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Component;

@Component
public class ReviewMapper {

    public DtoReview toDto(Review review) {
        DtoReview dto = new DtoReview();
        BeanUtils.copyProperties(review, dto);
        dto.setProductId(review.getProduct().getId());
        dto.setUserId(review.getUser().getId());
        return dto;
    }
}
