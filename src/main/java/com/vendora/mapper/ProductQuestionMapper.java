package com.vendora.mapper;

import com.vendora.dto.response.DtoProductQuestion;
import com.vendora.entities.ProductQuestion;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Component;

@Component
public class ProductQuestionMapper {

    public DtoProductQuestion toDto(ProductQuestion q) {
        DtoProductQuestion dto = new DtoProductQuestion();
        BeanUtils.copyProperties(q, dto);
        dto.setProductId(q.getProduct().getId());
        dto.setProductName(q.getProduct().getName());
        dto.setAnswered(q.getAnswerText() != null);
        return dto;
    }
}
