package com.vendora.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class DtoProductQuestionRequest {

    @NotNull(message = "Product ID must not be null")
    private Long productId;

    @NotBlank(message = "Question text must not be blank")
    @Size(max = 500, message = "Question must be at most 500 characters")
    private String questionText;
}
