package com.vendora.account.dto;

import com.vendora.shared.BaseDto;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class DtoAddress extends BaseDto {
    private String city;
    private String district;
    private String fullAddress;
    private String phoneNumber;
    private String zipCode;
}
