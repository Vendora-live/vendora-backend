package com.vendora.dto.request;

import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class DtoCustomerProfileRequest {
    @Size(max = 50, message = "First name must be at most 50 characters.")
    private String firstName;
    @Size(max = 50, message = "Last name must be at most 50 characters.")
    private String lastName;
    private Integer age;
    private String city;
    private String state;
    private String country;
}
