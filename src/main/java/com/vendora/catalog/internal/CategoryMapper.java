package com.vendora.catalog.internal;

import com.vendora.catalog.dto.DtoCategory;
import com.vendora.catalog.domain.Category;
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
