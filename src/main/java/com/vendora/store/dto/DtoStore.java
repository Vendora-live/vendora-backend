package com.vendora.store.dto;

import com.vendora.shared.BaseDto;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class DtoStore extends BaseDto {
    private String name;
    private String status;
    private Long ownerId;
}
