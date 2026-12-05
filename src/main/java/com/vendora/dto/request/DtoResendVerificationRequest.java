package com.vendora.dto.request;

import jakarta.validation.constraints.Email;
import lombok.Data;

@Data
public class DtoResendVerificationRequest {

    @Email(message = "Please enter a valid email.")
    private String email;
}
