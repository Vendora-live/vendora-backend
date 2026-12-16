package com.vendora.catalog.dto;

import com.vendora.shared.BaseDto;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class DtoCategory extends BaseDto {
    private String name;
    private Long parentId;
}
