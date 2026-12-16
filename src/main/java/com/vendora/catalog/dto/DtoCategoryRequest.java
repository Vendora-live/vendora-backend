package com.vendora.catalog.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class DtoCategoryRequest {
    @NotBlank(message = "Category name must not be empty.")
    private String name;

    private Long parentId;
}
