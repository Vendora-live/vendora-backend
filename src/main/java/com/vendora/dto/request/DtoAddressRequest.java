package com.vendora.dto.request;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class DtoAddressRequest {

    @NotBlank(message = "City can't be blank")
    private String city;

    @NotBlank(message = "District can't be blank")
    private String district;

    @NotBlank(message = "Full address can't be blank")
    private String fullAddress;

    @NotBlank(message = "Phone number can't be blank")
    private String phoneNumber;

    @NotBlank(message = "Zip code can't be blank")
    private String zipCode;
}
