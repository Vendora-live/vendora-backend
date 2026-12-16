package com.vendora.account.dto;

import jakarta.validation.constraints.Email;
import lombok.Data;

@Data
public class DtoForgotPasswordRequest {

    @Email(message = "Please enter a valid email.")
    private String email;
}
