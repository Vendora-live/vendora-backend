package com.vendora.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

@Data
public class DtoProductImage {
    private Long id;
    private String imageUrl;
    private Integer displayOrder;
    @JsonProperty("isPrimary")
    private boolean isPrimary;
}
