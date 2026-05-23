package com.vendora.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class DtoAnswerRequest {

    @NotBlank(message = "Answer text must not be blank")
    @Size(max = 1000, message = "Answer must be at most 1000 characters")
    private String answerText;
}
