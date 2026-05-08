package com.vendora.mapper;

import com.vendora.dto.response.DtoCategory;
import com.vendora.entities.Category;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Component;

@Component
public class CategoryMapper {

    public DtoCategory toDto(Category category) {
        DtoCategory dto = new DtoCategory();
        BeanUtils.copyProperties(category, dto);
        if (category.getParent() != null) {
            dto.setParentId(category.getParent().getId());
        }
        return dto;
    }
}
