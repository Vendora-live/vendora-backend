package com.vendora.account.dto;

import com.vendora.shared.BaseDto;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class DtoCustomerProfile extends BaseDto {
    private String firstName;
    private String lastName;
    private Integer age;
    private String city;
    private String state;
    private String country;
    private String membershipType;
    private Long userId;
}
