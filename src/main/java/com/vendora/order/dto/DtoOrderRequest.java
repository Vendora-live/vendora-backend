package com.vendora.order.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class DtoOrderRequest {
    @NotNull
    private Long addressId;
}
