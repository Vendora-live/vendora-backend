package com.vendora.mapper;

import com.vendora.dto.response.DtoProductQuestion;
import com.vendora.entities.ProductQuestion;
import com.vendora.utils.ReviewerName;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Component;

@Component
public class ProductQuestionMapper {

    public DtoProductQuestion toDto(ProductQuestion q) {
        DtoProductQuestion dto = new DtoProductQuestion();
        BeanUtils.copyProperties(q, dto);
        dto.setProductId(q.getProduct().getId());
        dto.setProductName(q.getProduct().getName());
        if (q.getAskedBy() != null) {
            dto.setCustomerName(ReviewerName.fromEmail(q.getAskedBy().getEmail()));
        }
        dto.setAnswered(q.getAnswerText() != null);
        return dto;
    }
}
