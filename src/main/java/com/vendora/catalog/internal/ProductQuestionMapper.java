package com.vendora.catalog.internal;

import com.vendora.catalog.dto.DtoProductQuestion;
import com.vendora.catalog.domain.ProductQuestion;
import com.vendora.account.ReviewerName;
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
            dto.setCustomerName(ReviewerName.of(q.getAskedBy()));
        }
        dto.setAnswered(q.getAnswerText() != null);
        return dto;
    }
}
